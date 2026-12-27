package com.jarvis.android.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.content.ContextCompat
import com.jarvis.android.core.model.JarvisLanguage
import com.jarvis.android.core.model.PersonalizationConfig
import com.jarvis.android.feature.voice.BilingualLanguageManager
import com.jarvis.android.feature.voice.ProcessedTranscript
import com.jarvis.android.feature.voice.SttPostProcessor
import com.jarvis.android.security.PermissionHelper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.sin

data class VoiceOption(
    val name: String,
    val localeTag: String,
    val isOfflineCapable: Boolean
)

/**
 * Upgraded v0.2.0 Bilingual Voice Engine:
 * - Unlocked Multilingual Speech-to-Text supporting Vietnamese, English, and mixed code-switching.
 * - Multi-hypothesis ranking & confidence verification via [SttPostProcessor].
 * - Delegates speech synthesis to [MultiVoiceTtsManager] (Vietnamese + mature male British English).
 * - Proper Xiaomi 15 microphone lifecycle management (instant teardown when paused or stopped).
 */
@Singleton
class VoiceEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val permissionHelper: PermissionHelper,
    private val multiVoiceTts: MultiVoiceTtsManager,
    private val languageManager: BilingualLanguageManager,
    private val sttPostProcessor: SttPostProcessor
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var speechRecognizer: SpeechRecognizer? = null
    private var ttsEnvelopeJob: Job? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    val isSpeaking: StateFlow<Boolean> = multiVoiceTts.isSpeaking
    val availableVoices: StateFlow<List<VoiceOption>> = multiVoiceTts.availableVoices
    val verifiedVoiceStatus: StateFlow<VerifiedVoiceStatus> = multiVoiceTts.verifiedStatus

    private val _voiceAmplitude = MutableStateFlow(0f)
    val voiceAmplitude: StateFlow<Float> = _voiceAmplitude.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _recognitionEvents = MutableSharedFlow<ProcessedTranscript>(extraBufferCapacity = 4)
    val recognitionEvents: SharedFlow<ProcessedTranscript> = _recognitionEvents.asSharedFlow()

    private val _finalTranscripts = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val finalTranscripts: SharedFlow<String> = _finalTranscripts.asSharedFlow()

    init {
        scope.launch {
            multiVoiceTts.isSpeaking.collect { speaking ->
                if (speaking) startTtsAmplitudeAnimation() else stopTtsAmplitudeAnimation()
            }
        }
    }

    /**
     * Starts unlocked bilingual Speech-to-Text recognition.
     * Supports Vietnamese, English, and mixed-language code-switching without locking to one locale.
     */
    fun startListening(
        autoDetect: Boolean = true,
        preferredLanguageCode: String = "vi",
        onNoSpeechOrError: (() -> Unit)? = null
    ) {
        val activeLang = languageManager.currentLanguage()
        if (!permissionHelper.hasMicPermission()) {
            _lastError.value = if (activeLang == JarvisLanguage.EN) {
                "Microphone permission is required to speak with JARVIS."
            } else {
                "Chưa được cấp quyền Microphone. Vui lòng cấp quyền để giao tiếp với JARVIS."
            }
            onNoSpeechOrError?.invoke()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _lastError.value = if (activeLang == JarvisLanguage.EN) {
                "Speech recognition service is unavailable on this device."
            } else {
                "Thiết bị hiện không có dịch vụ nhận diện giọng nói."
            }
            onNoSpeechOrError?.invoke()
            return
        }

        // Barge-in: speaking interrupts any ongoing JARVIS TTS immediately
        interruptSpeaking()
        _lastError.value = null
        _partialTranscript.value = ""

        mainHandler.post {
            try {
                speechRecognizer?.destroy()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
                speechRecognizer = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                    }

                    override fun onBeginningOfSpeech() {
                        _isListening.value = true
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0.05f, 1.0f)
                        _voiceAmplitude.value = normalized
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {}

                    override fun onEndOfSpeech() {
                        _isListening.value = false
                        _voiceAmplitude.value = 0f
                    }

                    override fun onError(error: Int) {
                        _isListening.value = false
                        _voiceAmplitude.value = 0f
                        if (error != SpeechRecognizer.ERROR_CLIENT) {
                            _lastError.value = mapSpeechError(error, languageManager.currentLanguage())
                        }
                        onNoSpeechOrError?.invoke()
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        _voiceAmplitude.value = 0f
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                        val scores = results?.getFloatArray(SpeechRecognizer.CONFIDENCE_SCORES)
                        val processed = sttPostProcessor.process(matches, scores)
                        if (processed.canonicalText.isNotBlank()) {
                            _partialTranscript.value = processed.canonicalText
                            _recognitionEvents.tryEmit(processed)
                            _finalTranscripts.tryEmit(processed.canonicalText)
                        } else {
                            onNoSpeechOrError?.invoke()
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val rawPartial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (rawPartial.isNotBlank()) {
                            val cleanPartial = sttPostProcessor.canonicalizeTerms(rawPartial)
                            _partialTranscript.value = cleanPartial
                            // Update live language hint as partial speech streams in
                            languageManager.detectAndResolve(cleanPartial)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val intent = buildBilingualRecognizerIntent(autoDetect, preferredLanguageCode)
                recognizer.startListening(intent)
                _isListening.value = true
            } catch (e: Exception) {
                _isListening.value = false
                _lastError.value = e.localizedMessage ?: "Speech recognition startup error"
                onNoSpeechOrError?.invoke()
            }
        }
    }

    private fun buildBilingualRecognizerIntent(autoDetect: Boolean, preferredCode: String): Intent {
        val allowedLocales = arrayListOf("vi-VN", "en-GB", "en-US")
        return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            // Generous silence windows for natural pauses, long sentences, and code-switching
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 800L)

            if (autoDetect) {
                // Google Speech Services / Android 13+ automatic bilingual detection extras
                putExtra("android.speech.extra.ENABLE_LANGUAGE_DETECTION", true)
                putStringArrayListExtra("android.speech.extra.LANGUAGE_DETECTION_ALLOWED_LANGUAGES", allowedLocales)
                putStringArrayListExtra("android.speech.extra.EXTRA_ADDITIONAL_LANGUAGES", allowedLocales)
                // Do NOT lock EXTRA_LANGUAGE to a single fixed locale; provide soft preference only
                val hintTag = if (languageManager.currentLanguage() == JarvisLanguage.EN) "en-US" else "vi-VN"
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, hintTag)
            } else {
                val fixedTag = if (preferredCode == "en") "en-GB" else "vi-VN"
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, fixedTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, fixedTag)
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            runCatching { speechRecognizer?.stopListening() }
            _isListening.value = false
            _voiceAmplitude.value = 0f
        }
    }

    fun releaseMicrophoneResources() {
        mainHandler.post {
            runCatching { speechRecognizer?.cancel() }
            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = null
            _isListening.value = false
            _voiceAmplitude.value = 0f
        }
    }

    fun speak(
        text: String,
        config: PersonalizationConfig,
        language: JarvisLanguage? = null,
        onCompleted: (() -> Unit)? = null
    ) {
        val resolvedLang = language
            ?: if (config.autoDetectLanguage) languageManager.detectAndResolve(text).responseLanguage
            else if (config.languageCode == "en") JarvisLanguage.EN else JarvisLanguage.VI
        multiVoiceTts.speak(text, resolvedLang, config, onCompleted)
    }

    fun interruptSpeaking() {
        multiVoiceTts.stop()
        stopTtsAmplitudeAnimation()
    }

    fun stopAllVoiceActivity() {
        releaseMicrophoneResources()
        interruptSpeaking()
    }

    fun syncBackgroundWakeService(enabled: Boolean, wakePhrase: String) {
        if (enabled && permissionHelper.hasMicPermission()) {
            val intent = Intent(context, JarvisWakeWordService::class.java).apply {
                putExtra(JarvisWakeWordService.EXTRA_WAKE_PHRASE, wakePhrase)
            }
            ContextCompat.startForegroundService(context, intent)
        } else {
            val stopIntent = Intent(context, JarvisWakeWordService::class.java).apply {
                action = JarvisWakeWordService.ACTION_STOP
            }
            runCatching { context.startService(stopIntent) }
        }
    }

    private fun startTtsAmplitudeAnimation() {
        ttsEnvelopeJob?.cancel()
        ttsEnvelopeJob = scope.launch {
            var tick = 0f
            while (isSpeaking.value) {
                val wave = 0.35f + 0.52f * abs(sin(tick)) * (0.6f + 0.4f * abs(sin(tick * 2.4f)))
                _voiceAmplitude.value = wave.coerceIn(0.1f, 1.0f)
                tick += 0.48f
                delay(40L)
            }
        }
    }

    private fun stopTtsAmplitudeAnimation() {
        ttsEnvelopeJob?.cancel()
        if (!_isListening.value) {
            _voiceAmplitude.value = 0f
        }
    }

    private fun mapSpeechError(errorCode: Int, lang: JarvisLanguage): String {
        val en = lang == JarvisLanguage.EN
        return when (errorCode) {
            SpeechRecognizer.ERROR_AUDIO ->
                if (en) "Microphone audio capture error." else "Lỗi thu âm từ microphone."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                if (en) "Microphone permission is missing." else "Thiếu quyền Microphone (RECORD_AUDIO)."
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                if (en) "Network unavailable for speech recognition. Install offline speech packs or check connection."
                else "Mạng không ổn định khi nhận diện giọng nói. Hãy cài gói giọng nói ngoại tuyến hoặc kiểm tra mạng."
            SpeechRecognizer.ERROR_NO_MATCH ->
                if (en) "I didn't catch that clearly. Please repeat." else "Tôi chưa nghe rõ câu nói. Vui lòng nhắc lại."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                if (en) "Speech recognizer is busy, one moment please." else "Bộ nhận diện đang bận, vui lòng đợi giây lát."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                if (en) "No speech detected." else "Không phát hiện thấy giọng nói."
            else ->
                if (en) "Speech recognition error ($errorCode)." else "Lỗi nhận diện giọng nói (mã $errorCode)."
        }
    }
}
