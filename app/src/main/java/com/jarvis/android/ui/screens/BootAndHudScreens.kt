package com.jarvis.android.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoMode
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jarvis.android.core.model.GraphicsQuality
import com.jarvis.android.core.model.HudMode
import com.jarvis.android.core.model.TaskStepStatus
import com.jarvis.android.ui.JarvisMainViewModel
import com.jarvis.android.ui.components.HologramCard
import com.jarvis.android.ui.components.HologramModuleTile
import com.jarvis.android.ui.components.JarvisActionButton
import com.jarvis.android.ui.components.JarvisTopBar
import com.jarvis.android.ui.components.StatusPill
import com.jarvis.android.ui.components.StopAllBadgeButton
import com.jarvis.android.ui.hud.JarvisHud2D
import com.jarvis.android.ui.hud.JarvisHud3D
import com.jarvis.android.ui.navigation.JarvisRoutes
import com.jarvis.android.ui.theme.LocalJarvisPalette
import com.jarvis.android.ui.theme.accentColor
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 1. SPLASH SCREEN
@Composable
fun SplashScreen(
    viewModel: JarvisMainViewModel,
    onNavigateNext: (String) -> Unit
) {
    val config by viewModel.config.collectAsState()
    val hudState by viewModel.hudState.collectAsState()
    val palette = LocalJarvisPalette.current

    LaunchedEffect(Unit) {
        delay(1100L)
        val dest = if (config.onboardingCompleted) JarvisRoutes.MAIN_HUD else JarvisRoutes.ONBOARDING
        onNavigateNext(dest)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(modifier = Modifier.size(220.dp)) {
                JarvisHud2D(state = hudState, voiceAmplitude = 0.25f)
            }
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = "${config.assistantName} ANDROID 0.1",
                style = MaterialTheme.typography.headlineLarge,
                color = palette.primary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "HOLOGRAM AI & ANDROID CONTROL SYSTEM",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary
            )
        }
    }
}

// 2. ONBOARDING SCREEN
@Composable
fun OnboardingScreen(
    viewModel: JarvisMainViewModel,
    onContinueToPermissions: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = "KHỞI TẠO HỆ THỐNG JARVIS",
                style = MaterialTheme.typography.headlineLarge,
                color = palette.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Trợ lý AI cá nhân & Điều khiển thiết bị Android thế hệ mới, tối ưu cho Xiaomi 15 Global (Snapdragon 8 Elite / HyperOS) và Android 10+.",
                style = MaterialTheme.typography.bodyLarge,
                color = palette.textSecondary
            )
            Spacer(modifier = Modifier.height(18.dp))

            HologramCard(modifier = Modifier.fillMaxWidth()) {
                Text("• HUD Hologram 2D & 3D OpenGL ES 3.0 thực thụ", color = palette.primary, fontWeight = FontWeight.Bold)
                Text("Tương tác chạm xoay 360°, phản hồi sóng âm theo giọng nói và tự động giảm tải nhiệt độ.", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                Spacer(modifier = Modifier.height(10.dp))
                Text("• Điều khiển bằng Giọng nói & Task Engine Đa bước", color = palette.primary, fontWeight = FontWeight.Bold)
                Text("Mở ứng dụng, bật đèn pin, chỉnh âm lượng, báo thức, đọc PDF, quét OCR/QR và chạy kịch bản Chơi Game.", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                Spacer(modifier = Modifier.height(10.dp))
                Text("• Bảo mật Tuyệt đối & 3 Cấp độ Tự chủ", color = palette.primary, fontWeight = FontWeight.Bold)
                Text("SAFE / ASSISTED / TRUSTED kèm nút khẩn cấp STOP ALL. API Key mã hóa bằng Android Keystore AES-256-GCM. Không yêu cầu root.", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
            }
        }

        JarvisActionButton(
            text = "TIẾP TỤC THIẾT LẬP QUYỀN",
            onClick = {
                viewModel.completeOnboarding()
                onContinueToPermissions()
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// 3. PERMISSION SETUP SCREEN
@Composable
fun PermissionSetupScreen(
    viewModel: JarvisMainViewModel,
    onContinueToHud: () -> Unit,
    onBack: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = LocalJarvisPalette.current
    val permissions by viewModel.permissions.collectAsState()

    val runtimeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "Thiết lập Quyền Android",
            subtitle = "Minh bạch lý do từng quyền — Bạn toàn quyền bật/tắt",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(permissions, key = { it.id }) { item ->
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = item.titleVi,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        StatusPill(
                            label = if (item.granted) "ĐÃ CẤP" else "CHƯA CẤP",
                            color = if (item.granted) palette.success else palette.warning
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = item.reasonVi,
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                    if (!item.granted) {
                        Spacer(modifier = Modifier.height(10.dp))
                        JarvisActionButton(
                            text = if (item.isSpecialAccess) "Mở Cài đặt Hệ thống" else "Cấp quyền ngay",
                            outlined = true,
                            onClick = {
                                if (item.runtimePermission != null) {
                                    runtimeLauncher.launch(item.runtimePermission)
                                } else {
                                    val intent = viewModel.getSpecialPermissionIntent(item.id)
                                    runCatching { context.startActivity(intent) }
                                }
                            }
                        )
                    }
                }
            }
        }

        Box(modifier = Modifier.padding(16.dp)) {
            JarvisActionButton(
                text = "VÀO TRUNG TÂM ĐIỀU KHIỂN MAIN HUD",
                onClick = onContinueToHud,
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Default.CheckCircle
            )
        }
    }
}

// 4. MAIN HUD SCREEN
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainHudScreen(
    viewModel: JarvisMainViewModel,
    onNavigate: (String) -> Unit
) {
    val palette = LocalJarvisPalette.current
    val config by viewModel.config.collectAsState()
    val hudState by viewModel.hudState.collectAsState()
    val telemetry by viewModel.telemetry.collectAsState()
    val voiceAmp by viewModel.voiceAmplitude.collectAsState()
    val isListening by viewModel.isListening.collectAsState()
    val partialTranscript by viewModel.partialTranscript.collectAsState()
    val lastReply by viewModel.lastAssistantReply.collectAsState()
    val currentPlan by viewModel.currentPlan.collectAsState()
    val statusBanner by viewModel.statusBanner.collectAsState()

    var currentTimeStr by remember { mutableStateOf("") }
    var currentDateStr by remember { mutableStateOf("") }
    var quickInput by remember { mutableStateOf("") }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissions()
        if (granted) viewModel.toggleMicListening()
    }

    LaunchedEffect(config.languageCode) {
        val locale = if (config.languageCode == "en") Locale.US else Locale("vi", "VN")
        val timeFmt = SimpleDateFormat("HH:mm:ss", locale)
        val dateFmt = SimpleDateFormat("EEE, dd/MM/yyyy", locale)
        while (true) {
            val now = Date()
            currentTimeStr = timeFmt.format(now)
            currentDateStr = dateFmt.format(now)
            delay(1000L)
        }
    }

    val stateAccent = hudState.accentColor(palette.primary)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top HUD Tactical Header: Real-time Clock, Date, AI State, Battery, Network & STOP ALL
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = currentTimeStr,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 22.sp,
                    color = palette.primary
                )
                Text(
                    text = "$currentDateStr • ${config.assistantName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPill(
                    label = if (config.languageCode == "en") hudState.labelEn else hudState.labelVi,
                    color = stateAccent
                )
                StopAllBadgeButton(onClick = { viewModel.triggerStopAll() })
            }
        }

        // Sub-telemetry bar: Battery, Temp, Connection, Autonomy, 2D/3D quick toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.BatteryChargingFull, null, tint = palette.primary, modifier = Modifier.size(15.dp))
                    Text(
                        text = "${telemetry.batteryPercent}% (${telemetry.batteryTempCelsius}°C)",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textPrimary
                    )
                }
                Text(
                    text = "• ${telemetry.networkTypeLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (telemetry.isOnline) palette.success else palette.warning
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusPill(
                    label = config.autonomyLevel.name,
                    color = palette.secondary
                )
                StatusPill(
                    label = if (config.hudMode == HudMode.HUD_3D) "3D GL" else "2D HUD",
                    color = palette.primary,
                    modifier = Modifier
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Central 2D / 3D Hologram Core Viewport
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(275.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (config.hudMode == HudMode.HUD_3D) {
                        JarvisHud3D(
                            state = hudState,
                            voiceAmplitude = voiceAmp,
                            quality = config.graphicsQuality,
                            batteryTempCelsius = telemetry.batteryTempCelsius,
                            autoThermalThrottle = config.autoThermalThrottle,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        JarvisHud2D(
                            state = hudState,
                            voiceAmplitude = voiceAmp,
                            glowEnabled = config.glowEffectsEnabled,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Corner HUD mode switches (Full 2D / Full 3D / Flip mode)
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        JarvisActionButton(
                            text = if (config.hudMode == HudMode.HUD_3D) "Đổi 2D" else "Đổi 3D",
                            outlined = true,
                            onClick = {
                                viewModel.setHudMode(
                                    if (config.hudMode == HudMode.HUD_3D) HudMode.HUD_2D else HudMode.HUD_3D
                                )
                            }
                        )
                        JarvisActionButton(
                            text = "Toàn màn hình",
                            outlined = true,
                            icon = Icons.Default.Fullscreen,
                            onClick = {
                                onNavigate(
                                    if (config.hudMode == HudMode.HUD_3D) JarvisRoutes.HUD_3D else JarvisRoutes.HUD_2D
                                )
                            }
                        )
                    }
                }
            }

            // Live Speech / Assistant Output Console
            item {
                HologramCard(modifier = Modifier.fillMaxWidth(), borderColor = stateAccent.copy(alpha = 0.55f)) {
                    if (isListening || partialTranscript.isNotBlank()) {
                        Text(
                            text = "NGƯỜI DÙNG: ${partialTranscript.ifBlank { "Đang lắng nghe giọng nói..." }}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.success
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    Text(
                        text = "${config.assistantName}: $lastReply",
                        style = MaterialTheme.typography.bodyLarge,
                        color = palette.textPrimary
                    )
                    if (!statusBanner.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "▸ $statusBanner",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.warning
                        )
                    }
                }
            }

            // Active Task Engine Plan & Autonomy Confirmation Card
            currentPlan?.let { plan ->
                val awaitingConfirm = plan.steps.any { it.status == TaskStepStatus.AWAITING_CONFIRMATION }
                if (!plan.isCompleted || awaitingConfirm) {
                    item {
                        HologramCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = if (awaitingConfirm) palette.warning else palette.primary
                        ) {
                            Text(
                                text = "TASK ENGINE • ${plan.intent.labelVi} (${plan.autonomyApplied.name})",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (awaitingConfirm) palette.warning else palette.primary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            plan.steps.forEach { step ->
                                Text(
                                    text = "${step.index}. [${step.status.name}] ${step.title}${step.resultSummary?.let { " → $it" } ?: ""}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.textPrimary
                                )
                            }
                            if (awaitingConfirm) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    JarvisActionButton(
                                        text = "XÁC NHẬN THỰC THI",
                                        onClick = { viewModel.confirmPendingTask() },
                                        accentColor = palette.success
                                    )
                                    JarvisActionButton(
                                        text = "HỦY",
                                        outlined = true,
                                        onClick = { viewModel.cancelPendingTask() },
                                        accentColor = palette.danger
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Surrounding 12 Tactical Functional Modules Grid
            item {
                Text(
                    text = "MÔ-ĐUN ĐIỀU KHIỂN HỆ THỐNG",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    maxItemsInEachRow = 2,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val tileMod = Modifier.fillMaxWidth(0.485f)
                    HologramModuleTile("Trợ lý AI & Hội thoại", "Chat, Lịch sử & Suy luận", Icons.Default.AutoAwesome, { onNavigate(JarvisRoutes.CHAT_HISTORY) }, tileMod)
                    HologramModuleTile("Điều khiển Giọng nói", "STT, TTS & Hey JARVIS", Icons.Default.GraphicEq, { onNavigate(JarvisRoutes.VOICE_ASSISTANT) }, tileMod)
                    HologramModuleTile("Điều khiển Thiết bị", "Đèn pin, Âm lượng, Gọi/SMS", Icons.Default.PhoneAndroid, { onNavigate(JarvisRoutes.DEVICE_CONTROL) }, tileMod)
                    HologramModuleTile("Quản lý Ứng dụng", "Tìm, mở & lệnh tắt", Icons.Default.Apps, { onNavigate(JarvisRoutes.APP_MANAGER) }, tileMod)
                    HologramModuleTile("Thị giác Camera", "OCR, Quét QR & Vật thể", Icons.Default.CameraAlt, { onNavigate(JarvisRoutes.CAMERA_VISION) }, tileMod)
                    HologramModuleTile("Trợ lý Tệp tin", "SAF, Đọc PDF & Ghi chú", Icons.Default.Folder, { onNavigate(JarvisRoutes.FILE_ASSISTANT) }, tileMod)
                    HologramModuleTile("Trung tâm Thông báo", "Lọc, ẩn OTP & Tóm tắt", Icons.Default.Notifications, { onNavigate(JarvisRoutes.NOTIFICATION_CENTER) }, tileMod)
                    HologramModuleTile("Giám sát Hệ thống", "Pin, Nhiệt độ, RAM, Mạng", Icons.Default.MonitorHeart, { onNavigate(JarvisRoutes.SYSTEM_MONITOR) }, tileMod)
                    HologramModuleTile("Tự động hóa", "Chơi Game, Ngủ, Làm việc", Icons.Default.AutoMode, { onNavigate(JarvisRoutes.AUTOMATION) }, tileMod)
                    HologramModuleTile("Bộ nhớ JARVIS", "Ký ức dài hạn & JSON", Icons.Default.Memory, { onNavigate(JarvisRoutes.MEMORY_MANAGER) }, tileMod)
                    HologramModuleTile("Tìm kiếm & Thời tiết", "Web, Đọc trang & Khí tượng", Icons.Default.Language, { onNavigate(JarvisRoutes.WEB_SEARCH) }, tileMod)
                    HologramModuleTile("Cài đặt & Cá nhân hóa", "AI Key, HUD, Bảo mật", Icons.Default.Settings, { onNavigate(JarvisRoutes.PERSONALIZATION) }, tileMod)
                }
            }

            // Quick Bottom Links to AI Provider, Security, Permissions & About
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    JarvisActionButton(
                        text = "AI Provider",
                        outlined = true,
                        icon = Icons.Default.Tune,
                        onClick = { onNavigate(JarvisRoutes.AI_PROVIDER_SETTINGS) },
                        modifier = Modifier.weight(1f)
                    )
                    JarvisActionButton(
                        text = "Bảo mật",
                        outlined = true,
                        icon = Icons.Default.Security,
                        onClick = { onNavigate(JarvisRoutes.SECURITY_SETTINGS) },
                        modifier = Modifier.weight(1f)
                    )
                    JarvisActionButton(
                        text = "Giới thiệu",
                        outlined = true,
                        onClick = { onNavigate(JarvisRoutes.ABOUT_JARVIS) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // One-handed Bottom Command & Voice Control Dock
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xEE050F1D))
                .border(1.dp, palette.surfaceBorder)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = quickInput,
                onValueChange = { quickInput = it },
                placeholder = { Text("Nhập lệnh cho ${config.assistantName}...", fontSize = 13.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                trailingIcon = {
                    if (quickInput.isNotBlank()) {
                        IconButton(onClick = {
                            viewModel.sendCommand(quickInput)
                            quickInput = ""
                        }) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Gửi", tint = palette.primary)
                        }
                    }
                }
            )

            // Activate Assistant Greeting Button
            IconButton(
                onClick = { viewModel.activateAssistantGreeting() },
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .border(1.dp, palette.secondary, CircleShape)
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = "Kích hoạt trợ lý", tint = palette.secondary)
            }

            // Primary Microphone Trigger
            FloatingActionButton(
                onClick = {
                    val hasMic = viewModel.permissions.value.firstOrNull { it.id == "mic" }?.granted == true
                    if (hasMic) {
                        viewModel.toggleMicListening()
                    } else {
                        micPermLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
                    }
                },
                containerColor = if (isListening) palette.success else palette.primary,
                contentColor = Color(0xFF00131A),
                shape = CircleShape,
                modifier = Modifier.size(52.dp)
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Default.MicOff else Icons.Default.Mic,
                    contentDescription = "Microphone"
                )
            }
        }
    }
}

// 5. DEDICATED HUD 2D SCREEN
@Composable
fun Hud2DScreen(
    viewModel: JarvisMainViewModel,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val hudState by viewModel.hudState.collectAsState()
    val voiceAmp by viewModel.voiceAmplitude.collectAsState()
    val config by viewModel.config.collectAsState()
    val telemetry by viewModel.telemetry.collectAsState()
    val lastReply by viewModel.lastAssistantReply.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "HUD 2D Tactical Radar",
            subtitle = "Vòng đồng tâm • Quét Radar • Sóng âm Giọng nói • Tiết kiệm pin",
            onBack = onBack,
            onStopAll = { viewModel.triggerStopAll() }
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            JarvisHud2D(
                state = hudState,
                voiceAmplitude = voiceAmp,
                glowEnabled = config.glowEffectsEnabled,
                modifier = Modifier.fillMaxSize()
            )
        }
        HologramCard(modifier = Modifier.padding(16.dp).fillMaxWidth()) {
            Text("TRẠNG THÁI: ${hudState.labelVi} | Pin ${telemetry.batteryPercent}% | RAM trống ${telemetry.availableRamMb} MB", style = MaterialTheme.typography.labelSmall, color = palette.primary)
            Spacer(modifier = Modifier.height(6.dp))
            Text(lastReply, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                JarvisActionButton(
                    text = "Đặt làm HUD Mặc định",
                    onClick = { viewModel.setHudMode(HudMode.HUD_2D) },
                    modifier = Modifier.weight(1f)
                )
                JarvisActionButton(
                    text = "Nói lệnh",
                    icon = Icons.Default.Mic,
                    onClick = { viewModel.toggleMicListening() },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

// 6. DEDICATED HUD 3D SCREEN
@Composable
fun Hud3DScreen(
    viewModel: JarvisMainViewModel,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val hudState by viewModel.hudState.collectAsState()
    val voiceAmp by viewModel.voiceAmplitude.collectAsState()
    val config by viewModel.config.collectAsState()
    val telemetry by viewModel.telemetry.collectAsState()
    val lastReply by viewModel.lastAssistantReply.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "HUD 3D OpenGL ES 3.0 Core",
            subtitle = "Vuốt 1 ngón để xoay 3D • Chụm 2 ngón thu phóng • GLSL Fresnel",
            onBack = onBack,
            onStopAll = { viewModel.triggerStopAll() }
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            JarvisHud3D(
                state = hudState,
                voiceAmplitude = voiceAmp,
                quality = config.graphicsQuality,
                batteryTempCelsius = telemetry.batteryTempCelsius,
                autoThermalThrottle = config.autoThermalThrottle,
                modifier = Modifier.fillMaxSize()
            )
            Text(
                text = "Đồ họa: ${config.graphicsQuality.name} (${config.graphicsQuality.particleCount} hạt 3D) • Nhiệt độ: ${telemetry.batteryTempCelsius}°C",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xAA030811))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            )
        }

        HologramCard(modifier = Modifier.padding(16.dp).fillMaxWidth()) {
            Text(lastReply, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                JarvisActionButton(
                    text = if (config.graphicsQuality == GraphicsQuality.HIGH_QUALITY) "Chuyển Performance" else "Chuyển High Quality",
                    outlined = true,
                    onClick = {
                        viewModel.setGraphicsQuality(
                            if (config.graphicsQuality == GraphicsQuality.HIGH_QUALITY) GraphicsQuality.PERFORMANCE
                            else GraphicsQuality.HIGH_QUALITY
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                JarvisActionButton(
                    text = "Đặt mặc định 3D",
                    onClick = { viewModel.setHudMode(HudMode.HUD_3D) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
