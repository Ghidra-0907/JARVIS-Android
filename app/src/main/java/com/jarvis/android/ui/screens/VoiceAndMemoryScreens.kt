package com.jarvis.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jarvis.android.memory.db.MemoryEntryEntity
import com.jarvis.android.ui.JarvisMainViewModel
import com.jarvis.android.ui.components.HologramCard
import com.jarvis.android.ui.components.JarvisActionButton
import com.jarvis.android.ui.components.JarvisTopBar
import com.jarvis.android.ui.components.StatusPill
import com.jarvis.android.ui.theme.LocalJarvisPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// 7. VOICE ASSISTANT SCREEN
@Composable
fun VoiceAssistantScreen(
    viewModel: JarvisMainViewModel,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val config by viewModel.config.collectAsState()
    val isListening by viewModel.isListening.collectAsState()
    val isSpeaking by viewModel.isSpeaking.collectAsState()
    val partialTranscript by viewModel.partialTranscript.collectAsState()
    val voiceError by viewModel.voiceError.collectAsState()
    val lastReply by viewModel.lastAssistantReply.collectAsState()
    val wakeRunning by viewModel.wakeServiceRunning.collectAsState()

    var editableCommand by remember { mutableStateOf("") }
    var wakePhraseInput by remember(config.wakePhrase) { mutableStateOf(config.wakePhrase) }

    LaunchedEffect(partialTranscript) {
        if (partialTranscript.isNotBlank()) {
            editableCommand = partialTranscript
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "Điều khiển Giọng nói",
            subtitle = "STT Tiếng Việt/Anh • Chỉnh sửa câu lệnh • TTS & Wake Word",
            onBack = onBack,
            onStopAll = { viewModel.triggerStopAll() }
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("TRẠNG THÁI MICROPHONE", style = MaterialTheme.typography.titleMedium, color = palette.primary)
                        StatusPill(
                            label = when {
                                isListening -> "ĐANG NGHE"
                                isSpeaking -> "ĐANG NÓI (TTS)"
                                else -> "SẴN SÀNG"
                            },
                            color = if (isListening) palette.success else palette.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        JarvisActionButton(
                            text = if (isListening) "Dừng nghe" else "Bắt đầu nói (${config.languageCode.uppercase()})",
                            icon = if (isListening) Icons.Default.MicOff else Icons.Default.Mic,
                            onClick = { viewModel.toggleMicListening() },
                            modifier = Modifier.weight(1f)
                        )
                        JarvisActionButton(
                            text = "Ngắt lời TTS",
                            outlined = true,
                            icon = Icons.AutoMirrored.Filled.VolumeOff,
                            enabled = isSpeaking,
                            onClick = { viewModel.interruptTts() }
                        )
                    }
                    if (!voiceError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Lưu ý: $voiceError", style = MaterialTheme.typography.bodyMedium, color = palette.warning)
                    }
                }
            }

            // Editable Voice Transcript & Text Fallback
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "KIỂM TRA / CHỈNH SỬA CÂU LỆNH TRƯỚC KHI GỬI",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = editableCommand,
                        onValueChange = { editableCommand = it },
                        label = { Text("Câu lệnh nhận diện hoặc nhập văn bản dự phòng") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        JarvisActionButton(
                            text = "Thực thi & Trả lời giọng nói",
                            enabled = editableCommand.isNotBlank(),
                            onClick = {
                                viewModel.sendCommand(editableCommand, speakReply = true)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        JarvisActionButton(
                            text = "Xóa",
                            outlined = true,
                            onClick = { editableCommand = "" }
                        )
                    }
                }
            }

            // Latest JARVIS response
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("PHẢN HỒI GẦN NHẤT CỦA ${config.assistantName}", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(lastReply, style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                }
            }

            // Wake Word ("Hey JARVIS") Configuration
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("CÂU ĐÁNH THỨC (WAKE WORD)", style = MaterialTheme.typography.titleMedium, color = palette.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tuân thủ giới hạn Microphone & Foreground Service của Android 14/15. Khi bật chạy nền, Android luôn hiển thị thông báo minh bạch trên thanh trạng thái.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = wakePhraseInput,
                        onValueChange = { wakePhraseInput = it },
                        label = { Text("Câu đánh thức (mặc định: hey jarvis)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Bật nhận diện Wake Word khi mở ứng dụng", color = palette.textPrimary)
                        Switch(
                            checked = config.wakeWordEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.setWakeWordConfig(enabled, config.wakeWordBackgroundService && enabled, wakePhraseInput)
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Dịch vụ Foreground lắng nghe nền", color = palette.textPrimary)
                            Text(
                                text = if (wakeRunning) "Đang chạy Foreground Service" else "Đang tắt (tiết kiệm pin tối đa)",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (wakeRunning) palette.success else palette.textSecondary
                            )
                        }
                        Switch(
                            checked = config.wakeWordBackgroundService,
                            enabled = config.wakeWordEnabled,
                            onCheckedChange = { bg ->
                                viewModel.setWakeWordConfig(config.wakeWordEnabled, bg, wakePhraseInput)
                            }
                        )
                    }
                }
            }
        }
    }
}

// 8. CHAT HISTORY SCREEN
@Composable
fun ChatHistoryScreen(
    viewModel: JarvisMainViewModel,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val conversations by viewModel.conversations.collectAsState()
    val activeMessages by viewModel.activeMessages.collectAsState()
    val searchResults by viewModel.chatSearchResults.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var newMessageText by remember { mutableStateOf("") }
    var confirmClearAll by remember { mutableStateOf(false) }

    val timeFmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "Hội thoại & Lịch sử",
            subtitle = "Ngữ cảnh hội thoại tiếp nối • Tìm kiếm • Xuất JSON",
            onBack = onBack,
            onStopAll = { viewModel.triggerStopAll() }
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    JarvisActionButton(
                        text = "Phiên mới",
                        icon = Icons.Default.Add,
                        onClick = { viewModel.startNewChatSession() },
                        modifier = Modifier.weight(1f)
                    )
                    JarvisActionButton(
                        text = "Xuất JSON",
                        outlined = true,
                        onClick = { viewModel.exportMemoriesToWorkspaceNote() },
                        modifier = Modifier.weight(1f)
                    )
                    JarvisActionButton(
                        text = "Xóa tất cả",
                        outlined = true,
                        accentColor = palette.danger,
                        onClick = { confirmClearAll = true }
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = {
                        searchQuery = it
                        viewModel.searchChatMessages(it)
                    },
                    label = { Text("Tìm kiếm tin nhắn trong lịch sử...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (searchQuery.isNotBlank()) {
                item {
                    Text("KẾT QUẢ TÌM KIẾM (${searchResults.size})", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                }
                items(searchResults, key = { it.id }) { msg ->
                    HologramCard(modifier = Modifier.fillMaxWidth()) {
                        Text("${msg.role} • ${timeFmt.format(Date(msg.timestamp))}", style = MaterialTheme.typography.labelSmall, color = palette.secondary)
                        Text(msg.content, color = palette.textPrimary)
                    }
                }
            } else {
                if (conversations.isNotEmpty()) {
                    item {
                        Text("CÁC PHIÊN HỘI THOẠI (${conversations.size})", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    }
                    items(conversations.take(6), key = { it.id }) { conv ->
                        HologramCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { viewModel.selectChatSession(conv.id) }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(conv.title, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                                    Text(timeFmt.format(Date(conv.updatedAt)), style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                                }
                                IconButton(onClick = { viewModel.deleteChatSession(conv.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Xóa phiên", tint = palette.danger)
                                }
                            }
                        }
                    }
                }

                item {
                    Text("NỘI DUNG PHIÊN HIỆN TẠI", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                }

                if (activeMessages.isEmpty()) {
                    item {
                        HologramCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                "Chưa có tin nhắn trong phiên này. Thử gửi: 'Mở YouTube', sau đó hỏi tiếp: 'Tìm video về AI'.",
                                color = palette.textSecondary
                            )
                        }
                    }
                } else {
                    items(activeMessages, key = { it.id }) { msg ->
                        val isUser = msg.role == "USER"
                        HologramCard(
                            modifier = Modifier.fillMaxWidth(),
                            borderColor = if (isUser) palette.secondary else palette.primary
                        ) {
                            Text(
                                text = "${msg.role} • ${msg.intentCategory} • ${timeFmt.format(Date(msg.timestamp))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isUser) palette.secondary else palette.primary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(msg.content, style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = newMessageText,
                onValueChange = { newMessageText = it },
                placeholder = { Text("Nhập câu hỏi hoặc lệnh tiếp nối...") },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            JarvisActionButton(
                text = "Gửi",
                enabled = newMessageText.isNotBlank(),
                onClick = {
                    viewModel.sendCommand(newMessageText, speakReply = false)
                    newMessageText = ""
                }
            )
        }
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Xác nhận xóa toàn bộ lịch sử?") },
            text = { Text("Hành động này sẽ xóa vĩnh viễn tất cả cuộc trò chuyện đã lưu trên thiết bị.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearAllChatHistory()
                    confirmClearAll = false
                }) { Text("XÓA TẤT CẢ", color = palette.danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) { Text("Hủy") }
            }
        )
    }
}

// 9. MEMORY MANAGER SCREEN
@Composable
fun MemoryManagerScreen(
    viewModel: JarvisMainViewModel,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val config by viewModel.config.collectAsState()
    val memories by viewModel.memories.collectAsState()
    val statusBanner by viewModel.statusBanner.collectAsState()

    var newCategory by remember { mutableStateOf("PREFERENCE") }
    var newKey by remember { mutableStateOf("") }
    var newValue by remember { mutableStateOf("") }
    var editingEntry by remember { mutableStateOf<MemoryEntryEntity?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var importJsonText by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "Quản lý Bộ nhớ JARVIS",
            subtitle = "Sở thích • Nhắc nhở • Không lưu mật khẩu/API Key",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (!statusBanner.isNullOrBlank()) {
                item {
                    HologramCard(modifier = Modifier.fillMaxWidth(), borderColor = palette.warning) {
                        Text(statusBanner!!, color = palette.warning)
                    }
                }
            }

            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Cho phép JARVIS ghi nhớ dài hạn", fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                            Text("Tắt công tắc này để tạm ngừng lưu thêm bộ nhớ mới", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                        }
                        Switch(
                            checked = config.memoryEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.updatePersonalization { it.copy(memoryEnabled = enabled) }
                            }
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        JarvisActionButton(
                            text = "Xuất JSON",
                            outlined = true,
                            onClick = { viewModel.exportMemoriesToWorkspaceNote() },
                            modifier = Modifier.weight(1f)
                        )
                        JarvisActionButton(
                            text = "Nhập JSON",
                            outlined = true,
                            onClick = { showImportDialog = true },
                            modifier = Modifier.weight(1f)
                        )
                        JarvisActionButton(
                            text = "Xóa hết",
                            outlined = true,
                            accentColor = palette.danger,
                            onClick = { viewModel.clearAllMemories() }
                        )
                    }
                }
            }

            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("THÊM GHI NHỚ MỚI", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("PREFERENCE", "USER_FACT", "REMINDER").forEach { cat ->
                            JarvisActionButton(
                                text = cat,
                                outlined = newCategory != cat,
                                onClick = { newCategory = cat },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newKey,
                        onValueChange = { newKey = it },
                        label = { Text("Chủ đề (VD: Game yêu thích)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = newValue,
                        onValueChange = { newValue = it },
                        label = { Text("Nội dung cần nhớ (VD: Delta Force)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    JarvisActionButton(
                        text = "Lưu vào Bộ nhớ",
                        enabled = newValue.isNotBlank(),
                        onClick = {
                            viewModel.addMemoryEntry(newCategory, newKey.ifBlank { newCategory }, newValue)
                            newKey = ""
                            newValue = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            item {
                Text("DỮ LIỆU ĐÃ GHI NHỚ (${memories.size})", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
            }

            items(memories, key = { it.id }) { mem ->
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("[${mem.category}] ${mem.memoryKey}", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(mem.memoryValue, style = MaterialTheme.typography.bodyLarge, color = palette.textPrimary)
                        }
                        Row {
                            IconButton(onClick = { editingEntry = mem }) {
                                Icon(Icons.Default.Edit, contentDescription = "Sửa", tint = palette.primary)
                            }
                            IconButton(onClick = { viewModel.deleteMemoryEntry(mem.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Xóa", tint = palette.danger)
                            }
                        }
                    }
                }
            }
        }
    }

    editingEntry?.let { entry ->
        var editKey by remember(entry) { mutableStateOf(entry.memoryKey) }
        var editVal by remember(entry) { mutableStateOf(entry.memoryValue) }
        AlertDialog(
            onDismissRequest = { editingEntry = null },
            title = { Text("Chỉnh sửa bộ nhớ") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = editKey, onValueChange = { editKey = it }, label = { Text("Chủ đề") })
                    OutlinedTextField(value = editVal, onValueChange = { editVal = it }, label = { Text("Nội dung") })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.updateMemoryEntry(entry.copy(memoryKey = editKey, memoryValue = editVal))
                    editingEntry = null
                }) { Text("LƯU") }
            },
            dismissButton = {
                TextButton(onClick = { editingEntry = null }) { Text("Hủy") }
            }
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Nhập dữ liệu Bộ nhớ (JSON)") },
            text = {
                OutlinedTextField(
                    value = importJsonText,
                    onValueChange = { importJsonText = it },
                    label = { Text("Dán chuỗi JSON đã xuất từ JARVIS") },
                    modifier = Modifier.fillMaxWidth().height(160.dp)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.importMemoriesFromJson(importJsonText)
                    importJsonText = ""
                    showImportDialog = false
                }) { Text("NHẬP DỮ LIỆU") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Hủy") }
            }
        )
    }
}
