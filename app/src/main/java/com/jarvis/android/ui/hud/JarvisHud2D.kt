package com.jarvis.android.ui.hud

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.jarvis.android.core.model.JarvisState
import com.jarvis.android.ui.theme.LocalJarvisPalette
import com.jarvis.android.ui.theme.accentColor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * High-efficiency 2D Hologram Core HUD with concentric tactical arcs, radar sweep,
 * data ticks, orbiting light particles, and voice-reactive waveform ring.
 */
@Composable
fun JarvisHud2D(
    state: JarvisState,
    voiceAmplitude: Float,
    glowEnabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val palette = LocalJarvisPalette.current
    val stateColor = state.accentColor(palette.primary)
    val speedFactor = when (state) {
        JarvisState.IDLE -> 0.75f
        JarvisState.LISTENING -> 1.8f
        JarvisState.THINKING -> 2.6f
        JarvisState.EXECUTING -> 2.2f
        JarvisState.SPEAKING -> 1.9f
        JarvisState.CONFIRMATION -> 1.25f
        JarvisState.ERROR -> 0.7f
        JarvisState.OFFLINE -> 0.4f
    }

    val transition = rememberInfiniteTransition(label = "hud2d_core")
    val phaseDeg by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = (14000 / speedFactor).toInt().coerceAtLeast(1800), easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase_deg"
    )
    val pulse by transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = (1600 / speedFactor).toInt().coerceAtLeast(420), easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core_pulse"
    )

    Canvas(modifier = modifier.fillMaxSize()) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxR = min(size.width, size.height) * 0.45f
        val ampBoost = (voiceAmplitude.coerceIn(0f, 1f) * 0.25f)

        // 1. Ambient holographic radial glow
        if (glowEnabled) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        stateColor.copy(alpha = 0.28f + ampBoost * 0.4f),
                        stateColor.copy(alpha = 0.07f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR * 1.12f
                ),
                radius = maxR * 1.12f,
                center = center
            )
        }

        // 2. Outer calibrated degree tick ring (60 ticks)
        val tickOuter = maxR * 0.98f
        for (i in 0 until 60) {
            val angleRad = ((i * 6f + phaseDeg * 0.15f) * PI / 180.0)
            val isMajor = i % 5 == 0
            val innerR = if (isMajor) tickOuter - maxR * 0.065f else tickOuter - maxR * 0.032f
            val p1 = Offset(
                center.x + cos(angleRad).toFloat() * innerR,
                center.y + sin(angleRad).toFloat() * innerR
            )
            val p2 = Offset(
                center.x + cos(angleRad).toFloat() * tickOuter,
                center.y + sin(angleRad).toFloat() * tickOuter
            )
            drawLine(
                color = stateColor.copy(alpha = if (isMajor) 0.72f else 0.28f),
                start = p1,
                end = p2,
                strokeWidth = if (isMajor) 3f else 1.5f,
                cap = StrokeCap.Round
            )
        }

        // 3. Outer segmented tactical orbital arcs
        val outerArcR = maxR * 0.85f
        rotate(degrees = phaseDeg, pivot = center) {
            val arcAngles = listOf(0f to 68f, 95f to 45f, 175f to 82f, 285f to 48f)
            for ((startA, sweepA) in arcAngles) {
                drawArc(
                    color = stateColor.copy(alpha = 0.75f),
                    startAngle = startA,
                    sweepAngle = sweepA,
                    useCenter = false,
                    topLeft = Offset(center.x - outerArcR, center.y - outerArcR),
                    size = Size(outerArcR * 2, outerArcR * 2),
                    style = Stroke(width = 4.5f, cap = StrokeCap.Round)
                )
            }
        }

        // 4. Counter-rotating inner orbital ring
        val midArcR = maxR * 0.68f
        rotate(degrees = -phaseDeg * 1.4f, pivot = center) {
            val midAngles = listOf(20f to 95f, 140f to 75f, 245f to 90f)
            for ((startA, sweepA) in midAngles) {
                drawArc(
                    color = palette.secondary.copy(alpha = 0.8f),
                    startAngle = startA,
                    sweepAngle = sweepA,
                    useCenter = false,
                    topLeft = Offset(center.x - midArcR, center.y - midArcR),
                    size = Size(midArcR * 2, midArcR * 2),
                    style = Stroke(width = 3.2f, cap = StrokeCap.Round)
                )
            }
        }

        // 5. Radar sweep sector
        rotate(degrees = phaseDeg * 1.8f, pivot = center) {
            drawArc(
                brush = Brush.sweepGradient(
                    0.0f to Color.Transparent,
                    0.82f to Color.Transparent,
                    1.0f to stateColor.copy(alpha = 0.24f),
                    center = center
                ),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = true,
                topLeft = Offset(center.x - midArcR, center.y - midArcR),
                size = Size(midArcR * 2, midArcR * 2)
            )
        }

        // 6. Voice-reactive radial waveform bars (48 bars around core)
        val waveBaseR = maxR * 0.45f
        val barCount = 48
        for (i in 0 until barCount) {
            val theta = (2.0 * PI * i / barCount)
            val harmonic = sin(theta * 5 + phaseDeg * 0.09).toFloat() * 0.5f + 0.5f
            val dynamicAmp = if (state == JarvisState.LISTENING || state == JarvisState.SPEAKING) {
                (0.15f + voiceAmplitude.coerceIn(0.05f, 1f) * 0.85f) * (0.4f + harmonic * 0.8f)
            } else {
                0.12f + harmonic * 0.14f
            }
            val rStart = waveBaseR
            val rEnd = waveBaseR + maxR * 0.16f * dynamicAmp
            drawLine(
                color = stateColor.copy(alpha = 0.65f + dynamicAmp * 0.3f),
                start = Offset(center.x + cos(theta).toFloat() * rStart, center.y + sin(theta).toFloat() * rStart),
                end = Offset(center.x + cos(theta).toFloat() * rEnd, center.y + sin(theta).toFloat() * rEnd),
                strokeWidth = 3.2f,
                cap = StrokeCap.Round
            )
        }

        // 7. Orbiting luminous particles
        for (p in 0 until 22) {
            val orbitR = maxR * (0.35f + ((p * 19) % 58) / 100f)
            val dir = if (p % 2 == 0) 1f else -1f
            val pAngle = ((phaseDeg * dir * (0.6f + (p % 4) * 0.25f) + p * 37f) * PI / 180.0)
            val px = center.x + cos(pAngle).toFloat() * orbitR
            val py = center.y + sin(pAngle).toFloat() * orbitR
            drawCircle(
                color = stateColor.copy(alpha = 0.78f),
                radius = if (p % 3 == 0) 4.2f else 2.5f,
                center = Offset(px, py)
            )
        }

        // 8. Central Arc Reactor Energy Nucleus (+ distinct confirmation halo ring)
        val coreR = maxR * 0.26f * pulse * (1f + ampBoost * 0.45f)
        if (state == JarvisState.CONFIRMATION) {
            drawCircle(
                color = Color(0xFFFFD54F).copy(alpha = 0.55f),
                radius = coreR * 1.32f,
                center = center,
                style = Stroke(width = 2.5f)
            )
        }
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.92f),
                    stateColor.copy(alpha = 0.88f),
                    stateColor.copy(alpha = 0.18f),
                    Color.Transparent
                ),
                center = center,
                radius = coreR * 1.45f
            ),
            radius = coreR * 1.45f,
            center = center
        )
        drawCircle(
            color = stateColor,
            radius = coreR,
            center = center,
            style = Stroke(width = 3.5f)
        )
    }
}
