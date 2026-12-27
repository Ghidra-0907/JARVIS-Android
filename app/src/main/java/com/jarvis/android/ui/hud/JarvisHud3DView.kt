package com.jarvis.android.ui.hud

import android.content.Context
import android.graphics.PixelFormat
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jarvis.android.core.math.Mesh3DGenerator
import com.jarvis.android.core.model.GraphicsQuality
import com.jarvis.android.core.model.JarvisState
import com.jarvis.android.ui.theme.LocalJarvisPalette
import com.jarvis.android.ui.theme.accentColor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * True hardware-accelerated OpenGL ES 3.0 3D Hologram Core for JARVIS.
 * Features:
 * - Real 3D UV-Sphere energy nucleus with Fresnel rim lighting & voice-reactive GLSL vertex displacement.
 * - Three nested 3D Torus orbital gimbal rings rotating across independent X/Y/Z axes.
 * - Expanding 3D spherical energy shockwave ring.
 * - 3D Fibonacci particle cloud rendered via radial soft-glow point sprites.
 * - Interactive 1-finger 3D orbit rotation (yaw/pitch with smooth inertia) + 2-finger pinch zoom.
 * - Automatic thermal & performance quality scaling for Xiaomi 15 Snapdragon 8 Elite.
 */
@Composable
fun JarvisHud3D(
    state: JarvisState,
    voiceAmplitude: Float,
    quality: GraphicsQuality,
    batteryTempCelsius: Float = 32f,
    autoThermalThrottle: Boolean = true,
    onCoreTap: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val palette = LocalJarvisPalette.current
    val stateColor = state.accentColor(palette.primary)

    val effectiveQuality = if (autoThermalThrottle && batteryTempCelsius >= 41.0f) {
        GraphicsQuality.PERFORMANCE
    } else {
        quality
    }

    val glView = remember(context) { JarvisGlSurfaceView(context) }
    glView.onCoreTap = onCoreTap

    LaunchedEffect(state, voiceAmplitude, effectiveQuality, stateColor) {
        glView.hudRenderer.updateState(
            state = state,
            amplitude = voiceAmplitude,
            quality = effectiveQuality,
            accentColor = stateColor
        )
    }

    DisposableEffect(lifecycleOwner, glView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glView.onPause()
        }
    }

    AndroidView(
        factory = { glView },
        modifier = modifier
    )
}

private class JarvisGlSurfaceView(context: Context) : GLSurfaceView(context) {

    val hudRenderer = JarvisHud3DRenderer()
    var onCoreTap: (() -> Unit)? = null
    private var downX = 0f
    private var downY = 0f
    private var prevX = 0f
    private var prevY = 0f
    private var downTimeMs = 0L
    private var movedBeyondSlop = false

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                movedBeyondSlop = true
                hudRenderer.adjustZoom(detector.scaleFactor)
                return true
            }
        }
    )

    init {
        setEGLContextClientVersion(3)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        setZOrderOnTop(false)
        setRenderer(hudRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        if (!scaleDetector.isInProgress) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    prevX = event.x
                    prevY = event.y
                    downTimeMs = SystemClock.uptimeMillis()
                    movedBeyondSlop = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - prevX
                    val dy = event.y - prevY
                    if (kotlin.math.hypot((event.x - downX).toDouble(), (event.y - downY).toDouble()) > 22.0) {
                        movedBeyondSlop = true
                    }
                    hudRenderer.addOrbitDelta(dx * 0.35f, dy * 0.35f)
                    prevX = event.x
                    prevY = event.y
                }
                MotionEvent.ACTION_UP -> {
                    val elapsed = SystemClock.uptimeMillis() - downTimeMs
                    if (!movedBeyondSlop && elapsed < 350L) {
                        performClick()
                        onCoreTap?.invoke()
                    }
                }
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}

private class JarvisHud3DRenderer : GLSurfaceView.Renderer {

    @Volatile private var currentState: JarvisState = JarvisState.IDLE
    @Volatile private var voiceAmp: Float = 0f
    @Volatile private var activeQuality: GraphicsQuality = GraphicsQuality.HIGH_QUALITY
    @Volatile private var colorR: Float = 0.0f
    @Volatile private var colorG: Float = 0.9f
    @Volatile private var colorB: Float = 1.0f

    @Volatile private var userYawDeg: Float = 18f
    @Volatile private var userPitchDeg: Float = 16f
    @Volatile private var yawVelocity: Float = 0f
    @Volatile private var cameraDistance: Float = 4.3f

    private var meshProgram = 0
    private var particleProgram = 0

    private var builtQuality: GraphicsQuality? = null
    private var coreSphere: GlMeshBuffers? = null
    private var ringInner: GlMeshBuffers? = null
    private var ringMid: GlMeshBuffers? = null
    private var ringOuter: GlMeshBuffers? = null
    private var energyWaveRing: GlMeshBuffers? = null
    private var particleBuffer: FloatBuffer? = null
    private var particleCount: Int = 0

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    private val startRealtimeMs = SystemClock.elapsedRealtime()

    fun updateState(
        state: JarvisState,
        amplitude: Float,
        quality: GraphicsQuality,
        accentColor: Color
    ) {
        currentState = state
        voiceAmp = amplitude.coerceIn(0f, 1f)
        activeQuality = quality
        colorR = accentColor.red
        colorG = accentColor.green
        colorB = accentColor.blue
    }

    fun addOrbitDelta(dYaw: Float, dPitch: Float) {
        userYawDeg = (userYawDeg + dYaw) % 360f
        userPitchDeg = (userPitchDeg + dPitch).coerceIn(-75f, 75f)
        yawVelocity = dYaw * 0.4f
    }

    fun adjustZoom(scaleFactor: Float) {
        if (scaleFactor > 0f) {
            cameraDistance = (cameraDistance / scaleFactor).coerceIn(2.6f, 6.8f)
        }
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        meshProgram = compileProgram(MESH_VERTEX_SHADER, MESH_FRAGMENT_SHADER)
        particleProgram = compileProgram(PARTICLE_VERTEX_SHADER, PARTICLE_FRAGMENT_SHADER)
        rebuildGeometry(activeQuality)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 44f, aspect, 0.5f, 25f)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (builtQuality != activeQuality) {
            rebuildGeometry(activeQuality)
        }

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val timeSec = (SystemClock.elapsedRealtime() - startRealtimeMs) / 1000f
        val speed = when (currentState) {
            JarvisState.IDLE -> 0.65f
            JarvisState.LISTENING -> 1.7f
            JarvisState.THINKING -> 2.6f
            JarvisState.EXECUTING -> 2.2f
            JarvisState.SPEAKING -> 1.85f
            JarvisState.CONFIRMATION -> 1.15f
            JarvisState.ERROR -> 0.8f
            JarvisState.OFFLINE -> 0.35f
        }

        // Snapdragon 8 Elite battery optimization: gentle frame pacing when completely idle & stationary
        if (currentState == JarvisState.IDLE && kotlin.math.abs(yawVelocity) < 0.01f) {
            try {
                Thread.sleep(10L)
            } catch (_: InterruptedException) {}
        }

        if (kotlin.math.abs(yawVelocity) > 0.01f) {
            userYawDeg = (userYawDeg + yawVelocity) % 360f
            yawVelocity *= 0.94f
        }

        // Camera setup with interactive user orbit
        Matrix.setLookAtM(
            viewMatrix, 0,
            0f, 0f, cameraDistance,
            0f, 0f, 0f,
            0f, 1f, 0f
        )
        val orbitRot = FloatArray(16)
        Matrix.setIdentityM(orbitRot, 0)
        Matrix.rotateM(orbitRot, 0, userPitchDeg, 1f, 0f, 0f)
        Matrix.rotateM(orbitRot, 0, userYawDeg, 0f, 1f, 0f)
        val rotatedView = FloatArray(16)
        Matrix.multiplyMM(rotatedView, 0, viewMatrix, 0, orbitRot, 0)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, rotatedView, 0)

        // Additive holographic blending
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glDepthMask(false)

        val pulseAmp = when (currentState) {
            JarvisState.LISTENING, JarvisState.SPEAKING -> 0.08f + voiceAmp * 0.26f
            JarvisState.THINKING -> 0.12f
            JarvisState.CONFIRMATION -> 0.09f
            else -> 0.035f
        }

        // 1. Draw Central 3D Energy Core Sphere
        coreSphere?.let { sphere ->
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.rotateM(modelMatrix, 0, timeSec * 28f * speed, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, timeSec * 14f * speed, 1f, 0f, 0f)
            drawMesh(sphere, timeSec * speed, pulseAmp, alpha = 0.85f)
        }

        // 2. Draw Three 3D Gimbal Torus Rings
        ringInner?.let { ring ->
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.rotateM(modelMatrix, 0, 35f + timeSec * 52f * speed, 1f, 0.4f, 0f)
            drawMesh(ring, timeSec * speed, pulseAmp * 0.35f, alpha = 0.78f)
        }
        ringMid?.let { ring ->
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.rotateM(modelMatrix, 0, -55f - timeSec * 38f * speed, 0.3f, 1f, 0.5f)
            drawMesh(ring, timeSec * speed, pulseAmp * 0.25f, alpha = 0.65f)
        }
        ringOuter?.let { ring ->
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.rotateM(modelMatrix, 0, 72f + timeSec * 24f * speed, 0.6f, 0.2f, 1f)
            drawMesh(ring, timeSec * speed, pulseAmp * 0.15f, alpha = 0.55f)
        }

        // 3. Draw Expanding 3D Energy Wave Pulse Ring
        energyWaveRing?.let { wave ->
            val wavePhase = (timeSec * 0.55f * speed) % 1.0f
            val scale = 0.65f + wavePhase * 1.15f
            val fade = (1.0f - wavePhase) * 0.62f
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.rotateM(modelMatrix, 0, 90f, 1f, 0f, 0f)
            Matrix.scaleM(modelMatrix, 0, scale, scale, scale)
            drawMesh(wave, timeSec, 0.0f, alpha = fade)
        }

        // 4. Draw 3D Volumetric Particle Field
        drawParticles(timeSec * speed)

        GLES30.glDepthMask(true)
    }

    private fun rebuildGeometry(quality: GraphicsQuality) {
        val bands = quality.sphereBands
        coreSphere = GlMeshBuffers.from(Mesh3DGenerator.createSphere(0.58f, bands, bands + 6))
        val torusSeg = if (quality == GraphicsQuality.HIGH_QUALITY) 56 else 34
        ringInner = GlMeshBuffers.from(Mesh3DGenerator.createTorus(0.92f, 0.024f, torusSeg, 12))
        ringMid = GlMeshBuffers.from(Mesh3DGenerator.createTorus(1.18f, 0.020f, torusSeg, 10))
        ringOuter = GlMeshBuffers.from(Mesh3DGenerator.createTorus(1.44f, 0.016f, torusSeg, 10))
        energyWaveRing = GlMeshBuffers.from(Mesh3DGenerator.createTorus(1.0f, 0.014f, torusSeg, 8))

        particleCount = quality.particleCount
        val rawParticles = Mesh3DGenerator.createParticleField(particleCount, 0.72f, 1.78f)
        particleBuffer = ByteBuffer.allocateDirect(rawParticles.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(rawParticles)
                position(0)
            }
        builtQuality = quality
    }

    private fun drawMesh(mesh: GlMeshBuffers, time: Float, displacementAmp: Float, alpha: Float) {
        GLES30.glUseProgram(meshProgram)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        val uMvp = GLES30.glGetUniformLocation(meshProgram, "uMVP")
        val uModel = GLES30.glGetUniformLocation(meshProgram, "uModel")
        val uColor = GLES30.glGetUniformLocation(meshProgram, "uColor")
        val uTime = GLES30.glGetUniformLocation(meshProgram, "uTime")
        val uAmp = GLES30.glGetUniformLocation(meshProgram, "uAmp")

        GLES30.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(uModel, 1, false, modelMatrix, 0)
        GLES30.glUniform4f(uColor, colorR, colorG, colorB, alpha)
        GLES30.glUniform1f(uTime, time)
        GLES30.glUniform1f(uAmp, displacementAmp)

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 0, mesh.vertexBuffer)

        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 0, mesh.normalBuffer)

        GLES30.glDrawElements(
            GLES30.GL_TRIANGLES,
            mesh.indexCount,
            GLES30.GL_UNSIGNED_SHORT,
            mesh.indexBuffer
        )

        GLES30.glDisableVertexAttribArray(0)
        GLES30.glDisableVertexAttribArray(1)
    }

    private fun drawParticles(time: Float) {
        val buf = particleBuffer ?: return
        GLES30.glUseProgram(particleProgram)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.rotateM(modelMatrix, 0, time * 14f, 0f, 1f, 0.2f)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        val uMvp = GLES30.glGetUniformLocation(particleProgram, "uMVP")
        val uColor = GLES30.glGetUniformLocation(particleProgram, "uColor")
        val uTime = GLES30.glGetUniformLocation(particleProgram, "uTime")
        val uPointScale = GLES30.glGetUniformLocation(particleProgram, "uPointScale")

        GLES30.glUniformMatrix4fv(uMvp, 1, false, mvpMatrix, 0)
        GLES30.glUniform4f(uColor, colorR, colorG, colorB, 0.82f)
        GLES30.glUniform1f(uTime, time)
        GLES30.glUniform1f(uPointScale, 9.0f + voiceAmp * 8.0f)

        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 4, GLES30.GL_FLOAT, false, 16, buf)
        GLES30.glDrawArrays(GLES30.GL_POINTS, 0, particleCount)
        GLES30.glDisableVertexAttribArray(0)
    }

    private fun compileProgram(vertexSrc: String, fragmentSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        return prog
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        return shader
    }

    private class GlMeshBuffers(
        val vertexBuffer: FloatBuffer,
        val normalBuffer: FloatBuffer,
        val indexBuffer: ShortBuffer,
        val indexCount: Int
    ) {
        companion object {
            fun from(data: Mesh3DGenerator.MeshData): GlMeshBuffers {
                val vb = ByteBuffer.allocateDirect(data.vertices.size * 4)
                    .order(ByteOrder.nativeOrder())
                    .asFloatBuffer()
                    .apply { put(data.vertices); position(0) }
                val nb = ByteBuffer.allocateDirect(data.normals.size * 4)
                    .order(ByteOrder.nativeOrder())
                    .asFloatBuffer()
                    .apply { put(data.normals); position(0) }
                val ib = ByteBuffer.allocateDirect(data.indices.size * 2)
                    .order(ByteOrder.nativeOrder())
                    .asShortBuffer()
                    .apply { put(data.indices); position(0) }
                return GlMeshBuffers(vb, nb, ib, data.indices.size)
            }
        }
    }

    companion object {
        private const val MESH_VERTEX_SHADER = """#version 300 es
            layout(location = 0) in vec3 aPosition;
            layout(location = 1) in vec3 aNormal;
            uniform mat4 uMVP;
            uniform mat4 uModel;
            uniform float uTime;
            uniform float uAmp;
            out vec3 vNormal;
            out vec3 vWorldPos;
            void main() {
                float wave = sin(aPosition.y * 9.0 + uTime * 4.2) * cos(aPosition.x * 7.0 - uTime * 3.1);
                vec3 displaced = aPosition + aNormal * (wave * uAmp);
                vNormal = mat3(uModel) * aNormal;
                vWorldPos = (uModel * vec4(displaced, 1.0)).xyz;
                gl_Position = uMVP * vec4(displaced, 1.0);
            }
        """

        private const val MESH_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            in vec3 vNormal;
            in vec3 vWorldPos;
            uniform vec4 uColor;
            uniform float uTime;
            out vec4 fragColor;
            void main() {
                vec3 n = normalize(vNormal);
                vec3 viewDir = normalize(vec3(0.0, 0.0, 4.2) - vWorldPos);
                float fresnel = pow(1.0 - clamp(abs(dot(n, viewDir)), 0.0, 1.0), 1.9);
                float scanline = 0.72 + 0.28 * sin(vWorldPos.y * 34.0 - uTime * 5.0);
                float coreGlow = 0.25 + fresnel * 1.15;
                vec3 rgb = uColor.rgb * coreGlow * scanline + vec3(0.18) * pow(fresnel, 3.0);
                float alpha = clamp((0.20 + fresnel * 0.85) * uColor.a, 0.05, 1.0);
                fragColor = vec4(rgb, alpha);
            }
        """

        private const val PARTICLE_VERTEX_SHADER = """#version 300 es
            layout(location = 0) in vec4 aParticle;
            uniform mat4 uMVP;
            uniform float uTime;
            uniform float uPointScale;
            out float vGlow;
            void main() {
                float pulse = 1.0 + 0.08 * sin(uTime * 2.5 + aParticle.w);
                vec3 pos = aParticle.xyz * pulse;
                gl_Position = uMVP * vec4(pos, 1.0);
                vGlow = 0.55 + 0.45 * sin(uTime * 3.4 + aParticle.w * 2.0);
                gl_PointSize = uPointScale * (0.7 + 0.6 * vGlow);
            }
        """

        private const val PARTICLE_FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            in float vGlow;
            uniform vec4 uColor;
            out vec4 fragColor;
            void main() {
                vec2 coord = gl_PointCoord - vec2(0.5);
                float dist = length(coord);
                if (dist > 0.5) discard;
                float radial = pow(1.0 - dist * 2.0, 1.8);
                fragColor = vec4(uColor.rgb * (0.8 + 0.4 * vGlow), radial * uColor.a * vGlow);
            }
        """
    }
}
