package com.jarvis.android.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import com.jarvis.android.MainActivity
import com.jarvis.android.R
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Transparent Android 14/15-compliant foreground microphone service for Wake Word ("Hey JARVIS").
 * - Only runs when user explicitly enables Background Wake Word AND RECORD_AUDIO permission is granted.
 * - Always shows an ongoing notification with instant Stop action.
 * - Never records or stores audio buffers; uses on-device SpeechRecognizer keyword detection.
 */
class JarvisWakeWordService : Service() {

    private var speechRecognizer: SpeechRecognizer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var isActive = false
    private var wakePhraseNormalized = "hey jarvis"

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        wakePhraseNormalized = intent?.getStringExtra(EXTRA_WAKE_PHRASE)
            ?.lowercase(Locale.ROOT)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "hey jarvis"

        createNotificationChannel()
        val notification = buildNotification()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isActive = true
            _isRunning.value = true
            startWakeListeningCycle()
        } catch (e: SecurityException) {
            _isRunning.value = false
            stopSelf()
        }
        return START_STICKY
    }

    private fun startWakeListeningCycle() {
        if (!isActive || !SpeechRecognizer.isRecognitionAvailable(this)) return
        mainHandler.post {
            try {
                speechRecognizer?.destroy()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
                speechRecognizer = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}

                    override fun onError(error: Int) {
                        if (isActive) {
                            mainHandler.postDelayed({ startWakeListeningCycle() }, 1800L)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        handleTranscriptMatches(results)
                        if (isActive) {
                            mainHandler.postDelayed({ startWakeListeningCycle() }, 900L)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        handleTranscriptMatches(partialResults)
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val recIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                    }
                }
                recognizer.startListening(recIntent)
            } catch (_: Exception) {
                if (isActive) {
                    mainHandler.postDelayed({ startWakeListeningCycle() }, 3000L)
                }
            }
        }
    }

    private fun handleTranscriptMatches(bundle: Bundle?) {
        val candidates = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
        for (candidate in candidates) {
            val lower = candidate.lowercase(Locale.ROOT)
            if (lower.contains(wakePhraseNormalized) || lower.contains("hey jarvis") || lower.contains("jarvis oi")) {
                _wakeEvents.tryEmit(candidate)
                val launchIntent = Intent(this, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    putExtra(EXTRA_TRIGGERED_BY_WAKE_WORD, true)
                    putExtra(EXTRA_WAKE_TRANSCRIPT, candidate)
                }
                startActivity(launchIntent)
                break
            }
        }
    }

    private fun stopSelfCleanly() {
        isActive = false
        _isRunning.value = false
        mainHandler.removeCallbacksAndMessages(null)
        speechRecognizer?.destroy()
        speechRecognizer = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        isActive = false
        _isRunning.value = false
        mainHandler.removeCallbacksAndMessages(null)
        speechRecognizer?.destroy()
        speechRecognizer = null
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.wake_service_channel_name),
            NotificationManager.IMPORTANCE_LOW
        )
        mgr.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            100,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            101,
            Intent(this, JarvisWakeWordService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(getString(R.string.wake_service_title))
            .setContentText(getString(R.string.wake_service_body))
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, "Tắt lắng nghe", stopIntent)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "jarvis_wake_word_channel"
        const val NOTIFICATION_ID = 7001
        const val ACTION_STOP = "com.jarvis.android.action.STOP_WAKE_WORD"
        const val EXTRA_WAKE_PHRASE = "extra_wake_phrase"
        const val EXTRA_TRIGGERED_BY_WAKE_WORD = "extra_triggered_by_wake_word"
        const val EXTRA_WAKE_TRANSCRIPT = "extra_wake_transcript"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _wakeEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
        val wakeEvents: SharedFlow<String> = _wakeEvents.asSharedFlow()
    }
}
