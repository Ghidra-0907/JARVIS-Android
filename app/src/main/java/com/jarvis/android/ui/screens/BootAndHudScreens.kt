package com.jarvis.android.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jarvis.android.core.model.GraphicsQuality
import com.jarvis.android.core.model.HudMode
import com.jarvis.android.core.model.JarvisState
import com.jarvis.android.ui.JarvisMainViewModel
import com.jarvis.android.ui.components.HologramCard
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
        delay(950L)
        val dest = if (config.onboardingCompleted) JarvisRoutes.MAIN_HUD else JarvisRoutes.ONBOARDING
        onNavigateNext(dest)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF01040A)),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(modifier = Modifier.size(220.dp)) {
                JarvisHud2D(state = hudState, voiceAmplitude = 0.2f)
            }
            Spacer(modifier = Modifier.height(18.dp))
            Text(
                text = config.assistantName.uppercase(),
                style = MaterialTheme.typography.headlineLarge,
                color = palette.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "VOICE-FIRST BILINGUAL CORE • v0.2.0",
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
            .background(Color(0xFF01040A))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(22.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = "JARVIS ANDROID 0.2.0",
                style = MaterialTheme.typography.headlineLarge,
                color = palette.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Voice-First Bilingual AI Assistant (Tiếng Việt & English) optimized for Xiaomi 15 Global.",
                style = MaterialTheme.typography.bodyLarge,
                color = palette.textSecondary
            )
            Spacer(modifier = Modifier.height(20.dp))

            HologramCard(modifier = Modifier.fillMaxWidth()) {
                Text("• Minimalist Centered Hologram Core", color = palette.primary, fontWeight = FontWeight.Bold)
                Text("Tap the core and speak naturally in Vietnamese, English, or mixed sentences. Switch between 2D and real 3D OpenGL by voice.", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                Spacer(modifier = Modifier.height(10.dp))
                Text("• Dual-Voice JARVIS Speech (VI + British English)", color = palette.primary, fontWeight = FontWeight.Bold)
                Text("Fast, composed conversational delivery with automatic language detection and mixed-phrase pronunciation.", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                Spacer(modifier = Modifier.height(10.dp))
                Text("• Voice-Only Approval & Privacy First", color = palette.primary, fontWeight = FontWeight.Bold)
                Text("Camera and sensitive operations always ask for verbal approval ('Đồng ý' / 'Yes' or 'Từ chối' / 'No'). Timeout always denies.", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
            }
        }

        JarvisActionButton(
            text = "CONTINUE TO PERMISSION SETUP",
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
            .background(Color(0xFF01040A))
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "Android Permissions",
            subtitle = "Transparent permission controls — Grant only what you need",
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
                            label = if (item.granted) "GRANTED" else "OPTIONAL",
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
                            text = if (item.isSpecialAccess) "Open System Settings" else "Grant Permission",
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
                text = "ENTER JARVIS CORE",
                onClick = onContinueToHud,
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Default.CheckCircle
            )
        }
    }
}

// 4. MINIMALIST VOICE-FIRST MAIN SCREEN (PART 2 - ONLY CENTERED JARVIS CORE)
@Composable
fun MainHudScreen(
    viewModel: JarvisMainViewModel,
    onNavigate: (String) -> Unit
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = LocalJarvisPalette.current
    val config by viewModel.config.collectAsState()
    val hudState by viewModel.hudState.collectAsState()
    val telemetry by viewModel.telemetry.collectAsState()
    val voiceAmp by viewModel.voiceAmplitude.collectAsState()
    val isListening by viewModel.isListening.collectAsState()
    val isSpeaking by viewModel.isSpeaking.collectAsState()
    val partialTranscript by viewModel.partialTranscript.collectAsState()
    val lastReply by viewModel.lastAssistantReply.collectAsState()

    var pendingRuntimePermission by remember { mutableStateOf<String?>(null) }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissions()
        if (granted) viewModel.toggleMicListening()
    }

    val osActionPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val perm = pendingRuntimePermission
        pendingRuntimePermission = null
        if (perm != null) {
            viewModel.onOsPermissionResult(perm, granted)
        }
    }

    // Bridge mandatory Android OS runtime permission dialogs AFTER verbal approval (PART 9.4)
    LaunchedEffect(viewModel) {
        viewModel.osPermissionRequests.collect { permission ->
            pendingRuntimePermission = permission
            osActionPermLauncher.launch(permission)
        }
    }

    // Xiaomi 15 lifecycle microphone hygiene
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.onHostLifecycleStop()
            } else if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val onCoreTapped = {
        val hasMic = viewModel.permissions.value.firstOrNull { it.id == "mic" }?.granted == true
        if (hasMic) {
            viewModel.toggleMicListening()
        } else {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val stateAccent = hudState.accentColor(palette.primary)
    val isBusy = hudState != JarvisState.IDLE && hudState != JarvisState.OFFLINE

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        stateAccent.copy(alpha = 0.08f),
                        Color(0xFF02060F),
                        Color(0xFF000205)
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Subtle, unobtrusive secondary settings overflow in top-right (alpha 0.25) + emergency STOP when active
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AnimatedVisibility(visible = isBusy || isSpeaking || isListening, enter = fadeIn(), exit = fadeOut()) {
                StopAllBadgeButton(onClick = { viewModel.triggerStopAll() })
            }
            IconButton(
                onClick = { onNavigate(JarvisRoutes.PERSONALIZATION) },
                modifier = Modifier.alpha(0.28f)
            ) {
                Icon(
                    imageVector = Icons.Default.MoreHoriz,
                    contentDescription = "Secondary Settings",
                    tint = palette.primary
                )
            }
        }

        // THE CENTERED JARVIS VISUAL CORE — Primary and almost exclusive visual element
        Box(
            modifier = Modifier
                .size(340.dp)
                .align(Alignment.Center),
            contentAlignment = Alignment.Center
        ) {
            if (config.hudMode == HudMode.HUD_3D) {
                JarvisHud3D(
                    state = hudState,
                    voiceAmplitude = voiceAmp,
                    quality = config.graphicsQuality,
                    batteryTempCelsius = telemetry.batteryTempCelsius,
                    autoThermalThrottle = config.autoThermalThrottle,
                    onCoreTap = onCoreTapped,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                JarvisHud2D(
                    state = hudState,
                    voiceAmplitude = voiceAmp,
                    glowEnabled = config.glowEffectsEnabled,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onCoreTapped
                        )
                )
            }
        }

        // Whisper-clean minimal state & live speech caption beneath the centered core (no cards, no menus)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (config.languageCode == "en") hudState.labelEn else hudState.labelVi,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                letterSpacing = 2.5.sp,
                color = stateAccent.copy(alpha = if (isBusy) 0.9f else 0.45f)
            )

            val subtitleText = when {
                isListening && partialTranscript.isNotBlank() -> partialTranscript
                isBusy || isSpeaking -> lastReply
                else -> ""
            }
            if (subtitleText.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textPrimary.copy(alpha = 0.82f),
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// 5. DEDICATED HUD 2D SCREEN (Secondary View)
@Composable
fun Hud2DScreen(
    viewModel: JarvisMainViewModel,
    onBack: () -> Unit
) {
    val palette = LocalJarvisPalette.current
    val hudState by viewModel.hudState.collectAsState()
    val voiceAmp by viewModel.voiceAmplitude.collectAsState()
    val config by viewModel.config.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF01040A))
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "HUD 2D Hologram",
            subtitle = "Say 'JARVIS, switch to 3D mode' to switch by voice",
            onBack = onBack,
            onStopAll = { viewModel.triggerStopAll() }
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clickable { viewModel.toggleMicListening() },
            contentAlignment = Alignment.Center
        ) {
            JarvisHud2D(
                state = hudState,
                voiceAmplitude = voiceAmp,
                glowEnabled = config.glowEffectsEnabled,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

// 6. DEDICATED HUD 3D SCREEN (Secondary View)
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF01040A))
            .navigationBarsPadding()
    ) {
        JarvisTopBar(
            title = "HUD 3D OpenGL ES 3.0",
            subtitle = "Say 'JARVIS, switch to 2D mode' to return to 2D by voice",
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
                onCoreTap = { viewModel.toggleMicListening() },
                modifier = Modifier.fillMaxSize()
            )
            Text(
                text = "${config.graphicsQuality.name} (${config.graphicsQuality.particleCount} particles) • ${telemetry.batteryTempCelsius}°C",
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

        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            JarvisActionButton(
                text = if (config.graphicsQuality == GraphicsQuality.HIGH_QUALITY) "Performance Mode" else "High Quality Mode",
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
                text = "Speak",
                icon = Icons.Default.Mic,
                onClick = { viewModel.toggleMicListening() },
                modifier = Modifier.weight(1f)
            )
        }
    }
}
