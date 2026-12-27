package com.jarvis.android.ui.screens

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.jarvis.android.core.FeatureAuditCatalog
import com.jarvis.android.core.model.AiProviderType
import com.jarvis.android.core.model.AutonomyLevel
import com.jarvis.android.core.model.GraphicsQuality
import com.jarvis.android.core.model.HudColorTheme
import com.jarvis.android.core.model.HudMode
import com.jarvis.android.core.model.JarvisModuleId
import com.jarvis.android.ui.JarvisMainViewModel
import com.jarvis.android.ui.components.FeatureStatusBadge
import com.jarvis.android.ui.components.HologramCard
import com.jarvis.android.ui.components.JarvisActionButton
import com.jarvis.android.ui.components.JarvisTopBar
import com.jarvis.android.ui.components.StatusPill
import com.jarvis.android.ui.navigation.JarvisRoutes
import com.jarvis.android.ui.theme.LocalJarvisPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 18. AI PROVIDER SETTINGS SCREEN
@Composable
fun AiProviderSettingsScreen(
    viewModel: JarvisMainViewModel,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val config by viewModel.config.collectAsState()
    val feedback by viewModel.aiTestFeedback.collectAsState()
    val testing by viewModel.aiTestLoading.collectAsState()

    var selectedProvider by remember(config.activeProvider) { mutableStateOf(config.activeProvider) }
    var apiKeyInput by remember { mutableStateOf("") }
    var modelInput by remember(config.selectedModel, selectedProvider) {
        mutableStateOf(
            if (selectedProvider == config.activeProvider) config.selectedModel
            else selectedProvider.defaultModel
        )
    }
    var baseUrlInput by remember(config.customBaseUrl, selectedProvider) {
        mutableStateOf(
            if (selectedProvider == config.activeProvider && config.customBaseUrl.isNotBlank()) config.customBaseUrl
            else selectedProvider.defaultBaseUrl
        )
    }
    var cloudConsent by remember(config.cloudDataConsent) { mutableStateOf(config.cloudDataConsent) }
    var maskedHint by remember(selectedProvider, feedback) { mutableStateOf(viewModel.getMaskedApiKey(selectedProvider)) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "Cấu hình AI Provider",
            subtitle = "Android Keystore AES-256-GCM • Local & Cloud AI",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("CHỌN NHÀ CUNG CẤP AI", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(8.dp))
                    AiProviderType.entries.forEach { provider ->
                        val active = selectedProvider == provider
                        JarvisActionButton(
                            text = "${if (active) "● " else ""}${provider.displayName}",
                            outlined = !active,
                            onClick = {
                                selectedProvider = provider
                                modelInput = provider.defaultModel
                                baseUrlInput = provider.defaultBaseUrl
                                maskedHint = viewModel.getMaskedApiKey(provider)
                            },
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                        )
                    }
                }
            }

            if (selectedProvider != AiProviderType.OFFLINE_LOCAL_RULES) {
                item {
                    HologramCard(modifier = Modifier.fillMaxWidth()) {
                        Text("THÔNG TIN KẾT NỐI & MODEL", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Trạng thái API Key hiện tại: $maskedHint", style = MaterialTheme.typography.bodyMedium, color = palette.secondary)
                        Spacer(modifier = Modifier.height(6.dp))
                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            label = { Text(if (selectedProvider.requiresApiKey) "Nhập API Key mới (bỏ trống để giữ key cũ)" else "Bearer Token (tùy chọn cho Local LLM)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = modelInput,
                            onValueChange = { modelInput = it },
                            label = { Text("Tên Model (VD: gemini-2.0-flash, gpt-4o-mini, llama3.2:3b)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = baseUrlInput,
                            onValueChange = { baseUrlInput = it },
                            label = { Text("Endpoint Base URL") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (selectedProvider.isCloud) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Đồng ý gửi câu lệnh lên AI Cloud", fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                                    Text("JARVIS không bao giờ gửi dữ liệu cá nhân lên cloud nếu công tắc này tắt.", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                }
                                Switch(checked = cloudConsent, onCheckedChange = { cloudConsent = it })
                            }
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    JarvisActionButton(
                        text = "Lưu Cấu Hình",
                        onClick = {
                            viewModel.saveProviderConfig(
                                provider = selectedProvider,
                                rawApiKeyInput = apiKeyInput,
                                modelName = modelInput,
                                customUrl = baseUrlInput,
                                cloudConsent = cloudConsent
                            )
                            apiKeyInput = ""
                            maskedHint = viewModel.getMaskedApiKey(selectedProvider)
                        },
                        modifier = Modifier.weight(1f)
                    )
                    JarvisActionButton(
                        text = "Kiểm tra Kết nối",
                        outlined = true,
                        onClick = { viewModel.testAiConnection(selectedProvider, baseUrlInput, modelInput) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (selectedProvider.requiresApiKey) {
                    Spacer(modifier = Modifier.height(8.dp))
                    JarvisActionButton(
                        text = "Xóa API Key khỏi Keystore",
                        outlined = true,
                        accentColor = palette.danger,
                        onClick = {
                            viewModel.deleteProviderApiKey(selectedProvider)
                            maskedHint = viewModel.getMaskedApiKey(selectedProvider)
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (testing) {
                item { CircularProgressIndicator(color = palette.primary) }
            }
            if (!feedback.isNullOrBlank()) {
                item {
                    HologramCard(modifier = Modifier.fillMaxWidth(), borderColor = palette.primary) {
                        Text(feedback!!, color = palette.textPrimary)
                    }
                }
            }
        }
    }
}

// 19. PERSONALIZATION & SETTINGS HUB SCREEN
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonalizationScreen(
    viewModel: JarvisMainViewModel,
    onNavigate: (String) -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val config by viewModel.config.collectAsState()
    val voices by viewModel.availableVoices.collectAsState()
    val verifiedVoice by viewModel.verifiedVoiceStatus.collectAsState()

    var nameInput by remember(config.assistantName) { mutableStateOf(config.assistantName) }
    var greetingInput by remember(config.greetingMessage) { mutableStateOf(config.greetingMessage) }
    var speechRate by remember(config.ttsSpeechRate) { mutableFloatStateOf(config.ttsSpeechRate) }
    var pitch by remember(config.ttsPitch) { mutableFloatStateOf(config.ttsPitch) }
    var ttsVol by remember(config.ttsVolume) { mutableFloatStateOf(config.ttsVolume) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "Cá nhân hóa & Cài đặt",
            subtitle = "Danh tính • Giao diện HUD 2D/3D • Giọng nói • Phím tắt hệ thống",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Quick Navigation to secondary Settings & Tools (kept off Main Screen to preserve pure minimalist core)
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    JarvisActionButton("AI Provider", onClick = { onNavigate(JarvisRoutes.AI_PROVIDER_SETTINGS) })
                    JarvisActionButton("Security & Autonomy", outlined = true, onClick = { onNavigate(JarvisRoutes.SECURITY_SETTINGS) })
                    JarvisActionButton("Permissions", outlined = true, onClick = { onNavigate(JarvisRoutes.PERMISSION_SETUP) })
                    JarvisActionButton("Voice Console", outlined = true, onClick = { onNavigate(JarvisRoutes.VOICE_ASSISTANT) })
                    JarvisActionButton("Chat History", outlined = true, onClick = { onNavigate(JarvisRoutes.CHAT_HISTORY) })
                    JarvisActionButton("Memory", outlined = true, onClick = { onNavigate(JarvisRoutes.MEMORY_MANAGER) })
                    JarvisActionButton("Device Control", outlined = true, onClick = { onNavigate(JarvisRoutes.DEVICE_CONTROL) })
                    JarvisActionButton("Apps", outlined = true, onClick = { onNavigate(JarvisRoutes.APP_MANAGER) })
                    JarvisActionButton("Camera Vision", outlined = true, onClick = { onNavigate(JarvisRoutes.CAMERA_VISION) })
                    JarvisActionButton("Files & PDF", outlined = true, onClick = { onNavigate(JarvisRoutes.FILE_ASSISTANT) })
                    JarvisActionButton("Automation", outlined = true, onClick = { onNavigate(JarvisRoutes.AUTOMATION) })
                    JarvisActionButton("System Monitor", outlined = true, onClick = { onNavigate(JarvisRoutes.SYSTEM_MONITOR) })
                    JarvisActionButton("Notifications", outlined = true, onClick = { onNavigate(JarvisRoutes.NOTIFICATION_CENTER) })
                    JarvisActionButton("Web & Weather", outlined = true, onClick = { onNavigate(JarvisRoutes.WEB_SEARCH) })
                    JarvisActionButton("About v0.2.0", outlined = true, onClick = { onNavigate(JarvisRoutes.ABOUT_JARVIS) })
                }
            }

            // Bilingual Intelligence & Continuous Voice Mode
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("BILINGUAL VOICE INTELLIGENCE (VI + EN)", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Tự động nhận diện ngôn ngữ Việt / Anh (Auto-Detect)", color = palette.textPrimary, modifier = Modifier.weight(1f))
                        Switch(checked = config.autoDetectLanguage, onCheckedChange = { v -> viewModel.updatePersonalization { it.copy(autoDetectLanguage = v) } })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Hội thoại liên tục (Continuous Conversation)", color = palette.textPrimary, modifier = Modifier.weight(1f))
                        Switch(checked = config.continuousConversation, onCheckedChange = { v -> viewModel.updatePersonalization { it.copy(continuousConversation = v) } })
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "• Giọng Việt đang dùng: ${verifiedVoice.selectedVietnameseVoice}\n" +
                            "• Giọng Anh đang dùng: ${verifiedVoice.selectedEnglishVoice} (${if (verifiedVoice.hasVerifiedBritishVoice) "Verified en-GB British" else "Device Fallback"})",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                }
            }

            // Identity & Language
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("DANH TÍNH TRỢ LÝ & NGÔN NGỮ", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = nameInput, onValueChange = { nameInput = it }, label = { Text("Tên trợ lý") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = greetingInput, onValueChange = { greetingInput = it }, label = { Text("Câu chào khởi động") }, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        JarvisActionButton(
                            text = "Tiếng Việt (Mặc định)",
                            outlined = config.languageCode != "vi",
                            onClick = { viewModel.updatePersonalization { it.copy(languageCode = "vi") } },
                            modifier = Modifier.weight(1f)
                        )
                        JarvisActionButton(
                            text = "English",
                            outlined = config.languageCode != "en",
                            onClick = { viewModel.updatePersonalization { it.copy(languageCode = "en") } },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    JarvisActionButton(
                        text = "Lưu Tên & Câu Chào",
                        onClick = {
                            viewModel.updatePersonalization {
                                it.copy(assistantName = nameInput.trim().ifBlank { "JARVIS" }, greetingMessage = greetingInput.trim())
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // HUD 2D/3D, Graphics Quality & Color Themes
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("ĐỒ HỌA HOLOGRAM HUD 2D / 3D", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HudMode.entries.forEach { mode ->
                            JarvisActionButton(
                                text = mode.labelVi,
                                outlined = config.hudMode != mode,
                                onClick = { viewModel.setHudMode(mode) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GraphicsQuality.entries.forEach { q ->
                            JarvisActionButton(
                                text = q.name,
                                outlined = config.graphicsQuality != q,
                                onClick = { viewModel.setGraphicsQuality(q) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Tự giảm đồ họa khi nóng máy (>41°C)", color = palette.textPrimary)
                        Switch(checked = config.autoThermalThrottle, onCheckedChange = { v -> viewModel.updatePersonalization { it.copy(autoThermalThrottle = v) } })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Hiệu ứng phát sáng Hologram Glow", color = palette.textPrimary)
                        Switch(checked = config.glowEffectsEnabled, onCheckedChange = { v -> viewModel.updatePersonalization { it.copy(glowEffectsEnabled = v) } })
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Màu chủ đạo HUD:", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HudColorTheme.entries.forEach { theme ->
                            JarvisActionButton(
                                text = theme.labelVi,
                                outlined = config.hudColorTheme != theme,
                                accentColor = Color(theme.primaryHex),
                                onClick = { viewModel.setHudColorTheme(theme) }
                            )
                        }
                    }
                }
            }

            // TTS Voice Tuning
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("GIỌNG NÓI TEXT-TO-SPEECH", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Tốc độ nói: ${"%.2f".format(speechRate)}x", color = palette.textPrimary)
                    Slider(
                        value = speechRate,
                        onValueChange = { speechRate = it },
                        onValueChangeFinished = { viewModel.updatePersonalization { it.copy(ttsSpeechRate = speechRate) } },
                        valueRange = 0.6f..1.8f
                    )
                    Text("Trầm bổng (0.92 = giọng nam trầm): ${"%.2f".format(pitch)}", color = palette.textPrimary)
                    Slider(
                        value = pitch,
                        onValueChange = { pitch = it },
                        onValueChangeFinished = { viewModel.updatePersonalization { it.copy(ttsPitch = pitch) } },
                        valueRange = 0.6f..1.4f
                    )
                    Text("Âm lượng giọng nói: ${(ttsVol * 100).toInt()}%", color = palette.textPrimary)
                    Slider(
                        value = ttsVol,
                        onValueChange = { ttsVol = it },
                        onValueChangeFinished = { viewModel.updatePersonalization { it.copy(ttsVolume = ttsVol) } },
                        valueRange = 0f..1f
                    )
                    if (voices.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Chọn gói giọng hệ thống (${voices.size} khả dụng):", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                        voices.take(5).forEach { v ->
                            TextButton(onClick = { viewModel.updatePersonalization { it.copy(preferredVoiceName = v.name) } }) {
                                Text(
                                    text = "${if (config.preferredVoiceName == v.name) "● " else "○ "}${v.name} (${v.localeTag}${if (v.isOfflineCapable) " • Offline" else ""})",
                                    color = if (config.preferredVoiceName == v.name) palette.primary else palette.textSecondary
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    JarvisActionButton(
                        text = "Nghe thử giọng nói JARVIS",
                        onClick = { viewModel.testVoiceOutput() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

// 20. SECURITY & AUTONOMY SETTINGS SCREEN
@Composable
fun SecuritySettingsScreen(
    viewModel: JarvisMainViewModel,
    onNavigatePermissions: () -> Unit,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val config by viewModel.config.collectAsState()
    val auditLogs by viewModel.auditLogs.collectAsState()
    var confirmWipe by remember { mutableStateOf(false) }

    val timeFmt = remember { SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "Bảo mật & Hệ thống Tự chủ",
            subtitle = "SAFE / ASSISTED / TRUSTED • Công tắc Mô-đun • Nhật ký Audit",
            onBack = onBack,
            onStopAll = { viewModel.triggerStopAll() }
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Autonomy Level Selector
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("CẤP ĐỘ TỰ CHỦ (AUTONOMY LEVEL)", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(8.dp))
                    AutonomyLevel.entries.forEach { level ->
                        val active = config.autonomyLevel == level
                        HologramCard(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            borderColor = if (active) palette.primary else palette.surfaceBorder,
                            onClick = { viewModel.setAutonomyLevel(level) }
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(level.titleVi, fontWeight = FontWeight.Bold, color = if (active) palette.primary else palette.textPrimary)
                                if (active) StatusPill(label = "ĐANG BẬT", color = palette.success)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(level.descriptionVi, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Quy tắc bất biến: Gọi điện, Gửi SMS, Xóa tệp và Chia sẻ dữ liệu luôn bắt buộc bạn xác nhận thủ công ở mọi chế độ.",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.warning
                    )
                }
            }

            // Per-Module Kill Switches
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("BẬT / TẮT TỪNG MÔ-ĐUN CHỨC NĂNG", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    JarvisModuleId.entries.filter { it != JarvisModuleId.SETTINGS }.forEach { mod ->
                        val isEnabled = mod.name !in config.disabledModules
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(mod.titleVi, color = palette.textPrimary)
                            Switch(checked = isEnabled, onCheckedChange = { viewModel.toggleModuleEnabled(mod, it) })
                        }
                    }
                }
            }

            // Permissions & Emergency Data Wipe
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    JarvisActionButton(
                        text = "Kiểm tra Quyền Android",
                        outlined = true,
                        onClick = onNavigatePermissions,
                        modifier = Modifier.weight(1f)
                    )
                    JarvisActionButton(
                        text = "Xóa sạch Dữ liệu & Key",
                        outlined = true,
                        accentColor = palette.danger,
                        onClick = { confirmWipe = true },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Activity Audit Log
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("NHẬT KÝ HOẠT ĐỘNG (${auditLogs.size})", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    TextButton(onClick = { viewModel.clearAuditLog() }) {
                        Text("Xóa nhật ký", color = palette.textSecondary)
                    }
                }
            }

            items(auditLogs.take(40), key = { it.id }) { log ->
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "${timeFmt.format(Date(log.timestamp))} • [${log.status}] ${log.toolName} (${log.autonomyMode})",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (log.status == "FAILED" || log.status == "ERROR") palette.danger else palette.primary
                    )
                    Text(log.details, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                }
            }
        }
    }

    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text("Xóa sạch dữ liệu và khóa bảo mật?") },
            text = { Text("Toàn bộ API Key trong Android Keystore, Bộ nhớ dài hạn, Lịch sử hội thoại và Nhật ký sẽ bị xóa ngay lập tức.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.wipeAllUserDataAndKeys()
                    confirmWipe = false
                }) { Text("XÓA VĨNH VIỄN", color = palette.danger) }
            },
            dismissButton = { TextButton(onClick = { confirmWipe = false }) { Text("Hủy") } }
        )
    }
}

// 21. ABOUT JARVIS & TRANSPARENT TESTING AUDIT MATRIX SCREEN
@Composable
fun AboutJarvisScreen(
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val auditEntries = remember { FeatureAuditCatalog.entries() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "About JARVIS 0.2.0",
            subtitle = "Voice-First Bilingual Architecture • Xiaomi 15 • Audit Matrix",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("JARVIS ANDROID 0.2.0 (v0.2.0)", style = MaterialTheme.typography.headlineMedium, color = palette.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Package: com.jarvis.android • Min SDK 29 (Android 10) • Target SDK 35 (Android 15)", style = MaterialTheme.typography.labelSmall, color = palette.secondary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Kiến trúc: Kotlin 2.0 + Jetpack Compose Material 3 Hologram + OpenGL ES 3.0 Custom Shaders + Clean Architecture MVVM + Hilt DI + Room + DataStore + Android Keystore AES-256-GCM + CameraX + ML Kit + WorkManager.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary
                    )
                }
            }

            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("TỐI ƯU XIAOMI 15 GLOBAL (SNAPDRAGON 8 ELITE / HYPEROS)", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "• Tự động đóng băng OpenGL ES 3.0 Renderer (0% GPU) ngay khi tắt màn hình hoặc chuyển ứng dụng.\n" +
                            "• Tự động hạ mức đồ họa 3D từ High Quality (720 hạt) sang Performance (220 hạt) khi nhiệt độ pin ≥ 41°C.\n" +
                            "• Lưu ý HyperOS: Nếu sử dụng Wake Word nền hoặc hẹn giờ WorkManager, hãy cấp 'Không hạn chế pin' (Battery Optimization) và bật 'Tự khởi chạy' trong Cài đặt ứng dụng HyperOS.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                }
            }

            item {
                Text("BẢNG TRẠNG THÁI CHỨC NĂNG & KIỂM THỬ MINH BẠCH", style = MaterialTheme.typography.labelSmall, color = palette.primary)
            }

            items(auditEntries, key = { "${it.moduleName}_${it.featureName}" }) { item ->
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(item.moduleName, fontWeight = FontWeight.Bold, color = palette.textPrimary, modifier = Modifier.weight(1f))
                        FeatureStatusBadge(status = item.status)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(item.featureName, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    if (!item.requiredPermission.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text("Yêu cầu / Giới hạn: ${item.requiredPermission}", style = MaterialTheme.typography.labelSmall, color = palette.warning)
                    }
                }
            }
        }
    }
}
