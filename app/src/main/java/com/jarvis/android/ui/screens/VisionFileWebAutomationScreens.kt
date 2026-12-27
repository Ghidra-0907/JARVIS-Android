package com.jarvis.android.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jarvis.android.feature.automation.AutomationStepSpec
import com.jarvis.android.ui.JarvisMainViewModel
import com.jarvis.android.ui.components.HologramCard
import com.jarvis.android.ui.components.JarvisActionButton
import com.jarvis.android.ui.components.JarvisTopBar
import com.jarvis.android.ui.components.StatusPill
import com.jarvis.android.ui.theme.LocalJarvisPalette

// 13. CAMERA VISION SCREEN
@Composable
fun CameraVisionScreen(
    viewModel: JarvisMainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = LocalJarvisPalette.current

    val permissions by viewModel.permissions.collectAsState()
    val hasCamPerm = permissions.firstOrNull { it.id == "camera" }?.granted == true
    val config by viewModel.config.collectAsState()

    val visionBitmap by viewModel.visionBitmap.collectAsState()
    val localResult by viewModel.localVisionResult.collectAsState()
    val aiAnswer by viewModel.aiVisionAnswer.collectAsState()
    val busy by viewModel.visionBusy.collectAsState()

    // PART 8.2: Camera never activates without explicit user approval (via voice approval token or explicit confirm dialog)
    var cameraActive by remember { mutableStateOf(viewModel.consumeApprovedCameraSession() && hasCamPerm) }
    var showManualCameraApprovalDialog by remember { mutableStateOf(false) }
    var showExternalUploadApprovalDialog by remember { mutableStateOf(false) }
    var visionQuestion by remember { mutableStateOf("Mô tả chi tiết hình ảnh này và dịch văn bản (nếu có) sang tiếng Việt.") }
    val imageCapture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }

    val camPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        viewModel.refreshPermissions()
        if (granted) cameraActive = true
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            viewModel.analyzeSelectedImageUri(uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "Thị giác Camera (Vision)",
            subtitle = "CameraX • ML Kit Vật thể, OCR, QR (Offline) • Hỏi đáp Ảnh AI",
            onBack = onBack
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
                        Text("NGUỒN HÌNH ẢNH", style = MaterialTheme.typography.titleMedium, color = palette.primary)
                        if (cameraActive && hasCamPerm) {
                            StatusPill(label = "● CAMERA ĐANG HOẠT ĐỘNG", color = palette.success)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        JarvisActionButton(
                            text = if (cameraActive) "Tắt Camera" else "Bật Camera (Cần cho phép)",
                            icon = Icons.Default.CameraAlt,
                            onClick = {
                                if (cameraActive) {
                                    cameraActive = false
                                } else {
                                    showManualCameraApprovalDialog = true
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        JarvisActionButton(
                            text = "Chọn Ảnh / Màn hình",
                            outlined = true,
                            icon = Icons.Default.Image,
                            onClick = { galleryLauncher.launch("image/*") },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (cameraActive && hasCamPerm) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(250.dp)
                                .clip(RoundedCornerShape(12.dp))
                        ) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    val previewView = PreviewView(ctx)
                                    val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                                    cameraProviderFuture.addListener({
                                        val provider = cameraProviderFuture.get()
                                        val preview = Preview.Builder().build().also {
                                            it.surfaceProvider = previewView.surfaceProvider
                                        }
                                        runCatching {
                                            provider.unbindAll()
                                            provider.bindToLifecycle(
                                                lifecycleOwner,
                                                CameraSelector.DEFAULT_BACK_CAMERA,
                                                preview,
                                                imageCapture
                                            )
                                        }
                                    }, ContextCompat.getMainExecutor(ctx))
                                    previewView
                                }
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        JarvisActionButton(
                            text = "CHỤP & PHÂN TÍCH NGAY (ON-DEVICE)",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                imageCapture.takePicture(
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageCapturedCallback() {
                                        override fun onCaptureSuccess(image: ImageProxy) {
                                            val bmp = image.toBitmap()
                                            image.close()
                                            viewModel.analyzeCapturedBitmap(bmp)
                                        }

                                        override fun onError(exception: ImageCaptureException) {}
                                    }
                                )
                            }
                        )
                    }
                }
            }

            if (busy) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.primary)
                    }
                }
            }

            visionBitmap?.let { bmp ->
                item {
                    HologramCard(modifier = Modifier.fillMaxWidth()) {
                        Text("KHUNG HÌNH ĐÃ CHỌN", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                        Spacer(modifier = Modifier.height(8.dp))
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Ảnh phân tích",
                            modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(8.dp)),
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            }

            localResult?.let { res ->
                item {
                    HologramCard(modifier = Modifier.fillMaxWidth()) {
                        Text("KẾT QUẢ PHÂN TÍCH CỤC BỘ (OFFLINE ML KIT)", style = MaterialTheme.typography.labelSmall, color = palette.success)
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(res.toVietnameseSummary(), color = palette.textPrimary)
                    }
                }
            }

            if (visionBitmap != null) {
                item {
                    HologramCard(modifier = Modifier.fillMaxWidth()) {
                        Text("HỎI ĐÁP & DỊCH THUẬT HÌNH ẢNH VỚI AI (CHỈ GỬI KHI BẠN BẤM)", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = visionQuestion,
                            onValueChange = { visionQuestion = it },
                            label = { Text("Câu hỏi về bức ảnh") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        JarvisActionButton(
                            text = "Phân tích chuyên sâu bằng AI Provider",
                            onClick = {
                                if (config.activeProvider.isCloud) {
                                    showExternalUploadApprovalDialog = true
                                } else {
                                    viewModel.askAiAboutCurrentImage(visionQuestion)
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (!aiAnswer.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(aiAnswer!!, color = palette.textPrimary)
                        }
                    }
                }
            }
        }
    }

    if (showManualCameraApprovalDialog) {
        AlertDialog(
            onDismissRequest = { showManualCameraApprovalDialog = false },
            title = { Text("Cho phép JARVIS truy cập Camera?") },
            text = { Text("JARVIS chỉ sử dụng camera để bạn chụp và phân tích khung hình hiện tại trên thiết bị, không bao giờ quay hay gửi ảnh ngầm.") },
            confirmButton = {
                TextButton(onClick = {
                    showManualCameraApprovalDialog = false
                    if (hasCamPerm) cameraActive = true
                    else camPermLauncher.launch(Manifest.permission.CAMERA)
                }) { Text("ĐỒNG Ý") }
            },
            dismissButton = {
                TextButton(onClick = { showManualCameraApprovalDialog = false }) { Text("Từ chối") }
            }
        )
    }

    if (showExternalUploadApprovalDialog) {
        AlertDialog(
            onDismissRequest = { showExternalUploadApprovalDialog = false },
            title = { Text("Xác nhận gửi ảnh tới dịch vụ AI bên ngoài?") },
            text = { Text("Để trả lời câu hỏi chuyên sâu, bức ảnh này sẽ được gửi một lần tới ${config.activeProvider.displayName} nhằm phân tích nội dung. Bạn có đồng ý gửi không?") },
            confirmButton = {
                TextButton(onClick = {
                    showExternalUploadApprovalDialog = false
                    viewModel.askAiAboutCurrentImage(visionQuestion)
                }) { Text("ĐỒNG Ý GỬI") }
            },
            dismissButton = {
                TextButton(onClick = { showExternalUploadApprovalDialog = false }) { Text("Từ chối") }
            }
        )
    }
}

// 14. FILE ASSISTANT SCREEN
@Composable
fun FileAssistantScreen(
    viewModel: JarvisMainViewModel,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val notes by viewModel.workspaceNotes.collectAsState()
    val deviceFiles by viewModel.deviceFiles.collectAsState()
    val openedDoc by viewModel.openedDocument.collectAsState()
    val docSummary by viewModel.documentSummary.collectAsState()
    val busy by viewModel.fileBusy.collectAsState()
    val statusBanner by viewModel.statusBanner.collectAsState()

    var noteTitle by remember { mutableStateOf("") }
    var noteContent by remember { mutableStateOf("") }
    var searchFileQuery by remember { mutableStateOf("") }
    var confirmDeleteName by remember { mutableStateOf<String?>(null) }
    var renameTargetName by remember { mutableStateOf<String?>(null) }

    val safOpenLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.readSafDocument(uri)
    }

    val safImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importSafDocument(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "Trợ lý Tệp tin & Tài liệu",
            subtitle = "SAF • Đọc & Tóm tắt PDF (PdfRenderer+OCR) • Ghi chú • Chia sẻ",
            onBack = onBack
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

            // SAF Document & PDF Reader
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("ĐỌC & TÓM TẮT TÀI LIỆU / PDF (STORAGE ACCESS FRAMEWORK)", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        JarvisActionButton(
                            text = "Mở PDF / Tài liệu / Ảnh",
                            icon = Icons.Default.FolderOpen,
                            onClick = { safOpenLauncher.launch(arrayOf("application/pdf", "text/*", "image/*")) },
                            modifier = Modifier.weight(1f)
                        )
                        JarvisActionButton(
                            text = "Sao chép vào JARVIS",
                            outlined = true,
                            onClick = { safImportLauncher.launch(arrayOf("*/*")) }
                        )
                    }
                    if (busy) {
                        Spacer(modifier = Modifier.height(8.dp))
                        CircularProgressIndicator(color = palette.primary)
                    }
                    openedDoc?.let { doc ->
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Tệp: ${doc.fileName} (${doc.pageCount} trang • ${doc.mimeType})", fontWeight = FontWeight.Bold, color = palette.success)
                        Spacer(modifier = Modifier.height(6.dp))
                        JarvisActionButton(
                            text = "Tóm tắt tài liệu bằng AI",
                            onClick = { viewModel.summarizeOpenedDocument() }
                        )
                        if (!docSummary.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(docSummary!!, color = palette.primary)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(doc.extractedText.take(1500), style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    }
                }
            }

            // Search Files / Images / Videos
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("TÌM KIẾM TỆP / ẢNH / VIDEO", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = searchFileQuery,
                        onValueChange = { searchFileQuery = it },
                        label = { Text("Tên tệp cần tìm") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        JarvisActionButton("Tất cả", onClick = { viewModel.searchDeviceFiles(searchFileQuery, "all") }, modifier = Modifier.weight(1f))
                        JarvisActionButton("Ảnh", outlined = true, onClick = { viewModel.searchDeviceFiles(searchFileQuery, "images") }, modifier = Modifier.weight(1f))
                        JarvisActionButton("Video", outlined = true, onClick = { viewModel.searchDeviceFiles(searchFileQuery, "videos") }, modifier = Modifier.weight(1f))
                    }
                    deviceFiles.take(8).forEach { entry ->
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("• ${entry.displayName}", color = palette.textPrimary, modifier = Modifier.weight(1f))
                            TextButton(onClick = { viewModel.openMediaEntryExternally(entry) }) {
                                Text("Mở", color = palette.primary)
                            }
                        }
                    }
                }
            }

            // Create Note / Text File
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("TẠO GHI CHÚ / TỆP VĂN BẢN MỚI", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(value = noteTitle, onValueChange = { noteTitle = it }, label = { Text("Tên tệp (VD: ke_hoach.txt)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(value = noteContent, onValueChange = { noteContent = it }, label = { Text("Nội dung tệp") }, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    JarvisActionButton(
                        text = "Lưu Tệp Văn Bản",
                        enabled = noteContent.isNotBlank(),
                        onClick = {
                            viewModel.saveWorkspaceNote(noteTitle, noteContent)
                            noteTitle = ""
                            noteContent = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Workspace Notes List (Rename, Copy, Share, Confirmed Delete)
            item {
                Text("KHO TỆP JARVIS (${notes.size})", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
            }
            items(notes, key = { it.name }) { note ->
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(note.name, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                            Text("${note.sizeBytes} bytes", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                        }
                        Row {
                            IconButton(onClick = { renameTargetName = note.name }) {
                                Text("Đổi tên", color = palette.primary, style = MaterialTheme.typography.labelSmall)
                            }
                            IconButton(onClick = { viewModel.duplicateNote(note.name) }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Sao chép", tint = palette.primary)
                            }
                            IconButton(onClick = { viewModel.shareNoteConfirmed(note.name) }) {
                                Icon(Icons.Default.Share, contentDescription = "Chia sẻ", tint = palette.secondary)
                            }
                            IconButton(onClick = { confirmDeleteName = note.name }) {
                                Icon(Icons.Default.Delete, contentDescription = "Xóa", tint = palette.danger)
                            }
                        }
                    }
                }
            }
        }
    }

    confirmDeleteName?.let { target ->
        AlertDialog(
            onDismissRequest = { confirmDeleteName = null },
            title = { Text("Xác nhận xóa tệp?") },
            text = { Text("Bạn có chắc chắn muốn xóa vĩnh viễn '$target'?") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteNoteConfirmed(target)
                    confirmDeleteName = null
                }) { Text("XÓA", color = palette.danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteName = null }) { Text("Hủy") } }
        )
    }

    renameTargetName?.let { oldName ->
        var newName by remember(oldName) { mutableStateOf(oldName) }
        AlertDialog(
            onDismissRequest = { renameTargetName = null },
            title = { Text("Đổi tên tệp") },
            text = { OutlinedTextField(value = newName, onValueChange = { newName = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.renameNote(oldName, newName)
                    renameTargetName = null
                }) { Text("ĐỔI TÊN") }
            },
            dismissButton = { TextButton(onClick = { renameTargetName = null }) { Text("Hủy") } }
        )
    }
}

// 15. AUTOMATION ENGINE SCREEN
@Composable
fun AutomationScreen(
    viewModel: JarvisMainViewModel,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val scenarios by viewModel.scenarios.collectAsState()
    val statusBanner by viewModel.statusBanner.collectAsState()

    var customName by remember { mutableStateOf("") }
    var customTrigger by remember { mutableStateOf("") }
    var minBatteryStr by remember { mutableStateOf("20") }
    var scheduleHourStr by remember { mutableStateOf("") }
    var scheduleMinStr by remember { mutableStateOf("") }
    val draftSteps = remember {
        mutableStateListOf(
            AutomationStepSpec(1, "Kiểm tra hệ thống", "get_system_status"),
            AutomationStepSpec(2, "Bật Không làm phiền", "open_dnd_or_toggle", mapOf("enabled" to "true"))
        )
    }
    var newStepAppOrTool by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "Tự động hóa (Automation)",
            subtitle = "Chế độ Chơi Game • Ngủ • Làm việc • Kịch bản tùy chỉnh WorkManager",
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

            items(scenarios, key = { it.id }) { sc ->
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(sc.name, style = MaterialTheme.typography.titleMedium, color = palette.primary, modifier = Modifier.weight(1f))
                        StatusPill(label = if (sc.isBuiltIn) "MẶC ĐỊNH" else "TÙY CHỈNH", color = palette.secondary)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(sc.description, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    sc.steps.forEach { st ->
                        Text("  ${st.order}. ${st.title} [${st.toolName}]", style = MaterialTheme.typography.labelSmall, color = palette.textPrimary)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        JarvisActionButton(
                            text = "Kích hoạt ngay",
                            icon = Icons.Default.PlayArrow,
                            onClick = { viewModel.runAutomationScenario(sc) }
                        )
                        if (!sc.isBuiltIn) {
                            JarvisActionButton(
                                text = "Xóa",
                                outlined = true,
                                accentColor = palette.danger,
                                onClick = { viewModel.deleteCustomScenario(sc.id) }
                            )
                        }
                    }
                }
            }

            // Custom Scenario Builder
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("TẠO KỊCH BẢN TÙY CHỈNH MỚI", style = MaterialTheme.typography.titleMedium, color = palette.primary)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = customName, onValueChange = { customName = it }, label = { Text("Tên kịch bản") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(value = customTrigger, onValueChange = { customTrigger = it }, label = { Text("Câu khẩu lệnh kích hoạt") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = minBatteryStr, onValueChange = { minBatteryStr = it }, label = { Text("Pin tối thiểu %") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = scheduleHourStr, onValueChange = { scheduleHourStr = it }, label = { Text("Giờ hẹn") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = scheduleMinStr, onValueChange = { scheduleMinStr = it }, label = { Text("Phút hẹn") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Các bước thực hiện (${draftSteps.size}):", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                    draftSteps.forEachIndexed { idx, step ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${idx + 1}. ${step.title}", color = palette.textPrimary, modifier = Modifier.weight(1f))
                            Row {
                                if (idx > 0) {
                                    TextButton(onClick = {
                                        val tmp = draftSteps[idx - 1]
                                        draftSteps[idx - 1] = draftSteps[idx]
                                        draftSteps[idx] = tmp
                                    }) { Text("↑") }
                                }
                                IconButton(onClick = { draftSteps.removeAt(idx) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Xóa bước", tint = palette.danger)
                                }
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newStepAppOrTool,
                            onValueChange = { newStepAppOrTool = it },
                            label = { Text("Thêm bước mở ứng dụng (VD: YouTube)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = {
                            if (newStepAppOrTool.isNotBlank()) {
                                draftSteps.add(
                                    AutomationStepSpec(
                                        order = draftSteps.size + 1,
                                        title = "Mở $newStepAppOrTool",
                                        toolName = "open_app",
                                        arguments = mapOf("query" to newStepAppOrTool.trim())
                                    )
                                )
                                newStepAppOrTool = ""
                            }
                        }) {
                            Icon(Icons.Default.Add, contentDescription = "Thêm bước", tint = palette.primary)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    JarvisActionButton(
                        text = "Lưu Kịch Bản & Lịch WorkManager",
                        enabled = customName.isNotBlank() && draftSteps.isNotEmpty(),
                        onClick = {
                            viewModel.saveCustomAutomationScenario(
                                existingId = null,
                                name = customName,
                                description = "Kịch bản tự chọn (${draftSteps.size} bước)",
                                triggerPhrase = customTrigger.ifBlank { customName },
                                steps = draftSteps.toList(),
                                minBattery = minBatteryStr.toIntOrNull(),
                                scheduleHour = scheduleHourStr.toIntOrNull(),
                                scheduleMinute = scheduleMinStr.toIntOrNull()
                            )
                            customName = ""
                            customTrigger = ""
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

// 17. WEB SEARCH & WEATHER SCREEN
@Composable
fun WebSearchScreen(
    viewModel: JarvisMainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val palette = LocalJarvisPalette.current
    val results by viewModel.webResults.collectAsState()
    val pageSummary by viewModel.webPageSummary.collectAsState()
    val weather by viewModel.weatherReport.collectAsState()
    val busy by viewModel.webBusy.collectAsState()
    val error by viewModel.webError.collectAsState()

    var searchInput by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf("") }
    var cityInput by remember { mutableStateOf("Hà Nội") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.backgroundDeep)
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "Tìm kiếm Web & Thời tiết",
            subtitle = "DuckDuckGo • Wikipedia • Đọc/Tóm tắt URL • Open-Meteo Live",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (busy) {
                item {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = palette.primary)
                    }
                }
            }
            if (!error.isNullOrBlank()) {
                item {
                    HologramCard(modifier = Modifier.fillMaxWidth(), borderColor = palette.danger) {
                        Text("Lỗi kết nối: $error", color = palette.danger)
                    }
                }
            }

            // Live Weather Card
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("THỜI TIẾT TRỰC TUYẾN (OPEN-METEO)", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = cityInput, onValueChange = { cityInput = it }, label = { Text("Thành phố") }, singleLine = true, modifier = Modifier.weight(1f))
                        JarvisActionButton(text = "Xem thời tiết", onClick = { viewModel.fetchWeather(cityInput) })
                    }
                    weather?.let { wx ->
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(wx.toSummaryVi(), color = palette.textPrimary)
                    }
                }
            }

            // Web Search Card
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("TRA CỨU THÔNG TIN & KỸ THUẬT", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = searchInput, onValueChange = { searchInput = it }, label = { Text("Từ khóa tìm kiếm") }, singleLine = true, modifier = Modifier.weight(1f))
                        JarvisActionButton(text = "Tìm", enabled = searchInput.isNotBlank(), onClick = { viewModel.performWebSearch(searchInput) })
                    }
                }
            }

            // Direct URL Reader & Summarizer
            item {
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("ĐỌC & TÓM TẮT TRANG WEB BẤT KỲ", style = MaterialTheme.typography.labelSmall, color = palette.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = urlInput, onValueChange = { urlInput = it }, label = { Text("URL (VD: https://...)") }, singleLine = true, modifier = Modifier.weight(1f))
                        JarvisActionButton(text = "Đọc URL", outlined = true, enabled = urlInput.isNotBlank(), onClick = { viewModel.readAndSummarizeUrl(urlInput) })
                    }
                    if (!pageSummary.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(pageSummary!!, color = palette.textPrimary)
                    }
                }
            }

            items(results, key = { it.url }) { item ->
                HologramCard(modifier = Modifier.fillMaxWidth()) {
                    Text("${item.title} [${item.source}]", fontWeight = FontWeight.Bold, color = palette.primary)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(item.snippet, color = palette.textPrimary)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        JarvisActionButton(
                            text = "Đọc & Tóm tắt",
                            outlined = true,
                            onClick = { viewModel.readAndSummarizeUrl(item.url) }
                        )
                        JarvisActionButton(
                            text = "Mở trình duyệt",
                            outlined = true,
                            onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        )
                    }
                }
            }
        }
    }
}
