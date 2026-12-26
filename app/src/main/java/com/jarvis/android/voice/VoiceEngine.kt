package com.jarvis.android.voice

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.content.ContextCompat
import com.jarvis.android.core.model.PersonalizationConfig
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
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.sin

data class VoiceOption(
    val name: String,
    val localeTag: String,
    val isOfflineCapable: Boolean
)

/**
 * Full-duplex Voice Assistant Engine handling:
 * - Bilingual Speech-to-Text (vi-VN & en-US) with live partial transcripts & RMS amplitude.
 * - Calm male-styled Text-to-Speech synchronized with HUD energy core animation.
 * - In-app and Android 14/15 Foreground Service Wake Word ("Hey JARVIS") control.
 */
@Singleton
class VoiceEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val permissionHelper: PermissionHelper
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var ttsEnvelopeJob: Job? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _voiceAmplitude = MutableStateFlow(0f)
    val voiceAmplitude: StateFlow<Float> = _voiceAmplitude.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    private val _finalTranscripts = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val finalTranscripts: SharedFlow<String> = _finalTranscripts.asSharedFlow()

    init {
        initializeTts()
    }

    private fun initializeTts() {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                refreshAvailableVoices()
                configureDefaultVoice("vi")
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                        startTtsAmplitudeAnimation()
                    }

                    override fun onDone(utteranceId: String?) {
                        stopTtsAmplitudeAnimation()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        stopTtsAmplitudeAnimation()
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        stopTtsAmplitudeAnimation()
                    }
                })
            }
        }
    }

    private fun refreshAvailableVoices() {
        val engineVoices = runCatching { tts?.voices.orEmpty() }.getOrDefault(emptySet())
        val filtered = engineVoices
            .filter { v ->
                val lang = v.locale?.language.orEmpty()
                lang == "vi" || lang == "en"
            }
            .map { v ->
                VoiceOption(
                    name = v.name,
                    localeTag = v.locale.toLanguageTag(),
                    isOfflineCapable = !v.isNetworkConnectionRequired
                )
            }
            .sortedWith(compareBy({ !it.localeTag.startsWith("vi") }, { !it.isOfflineCapable }, { it.name }))
        _availableVoices.value = filtered
    }

    private fun configureDefaultVoice(languageCode: String, preferredVoiceName: String = "") {
        val engine = tts ?: return
        val targetLocale = if (languageCode == "en") Locale.US else Locale("vi", "VN")
        engine.language = targetLocale

        val voices = runCatching { engine.voices.orEmpty() }.getOrDefault(emptySet())
        val chosen = when {
            preferredVoiceName.isNotBlank() -> voices.firstOrNull { it.name == preferredVoiceName }
            else -> {
                // Prefer male-sounding voice profile if available for target language
                voices.firstOrNull {
                    it.locale.language == targetLocale.language &&
                        (it.name.contains("male", ignoreCase = true) ||
                            it.name.contains("-vid", ignoreCase = true) ||
                            it.name.contains("-vnm", ignoreCase = true) ||
                            it.name.contains("iom", ignoreCase = true))
                } ?: voices.firstOrNull { it.locale.language == targetLocale.language && !it.isNetworkConnectionRequired }
            }
        }
        if (chosen != null) {
            runCatching { engine.voice = chosen }
        }
    }

    fun startListening(languageCode: String = "vi") {
        if (!permissionHelper.hasMicPermission()) {
            _lastError.value = "Chưa được cấp quyền Microphone. Vui lòng cấp quyền để nói chuyện với JARVIS."
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            _lastError.value = "Thiết bị hiện không có dịch vụ nhận diện giọng nói. Bạn vẫn có thể nhập lệnh văn bản."
            return
        }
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
                        _lastError.value = mapSpeechError(error)
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        _voiceAmplitude.value = 0f
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val best = matches?.firstOrNull()?.trim().orEmpty()
                        if (best.isNotBlank()) {
                            _partialTranscript.value = best
                            _finalTranscripts.tryEmit(best)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (partial.isNotBlank()) {
                            _partialTranscript.value = partial
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })

                val localeTag = if (languageCode == "en") "en-US" else "vi-VN"
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                }
                recognizer.startListening(intent)
                _isListening.value = true
            } catch (e: Exception) {
                _isListening.value = false
                _lastError.value = "Không thể khởi động nhận diện giọng nói: ${e.localizedMessage ?: "Lỗi hệ thống"}"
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

    fun speak(text: String, config: PersonalizationConfig) {
        if (!ttsReady || text.isBlank() || config.ttsVolume <= 0.01f) return
        val engine = tts ?: return
        configureDefaultVoice(config.languageCode, config.preferredVoiceName)
        engine.setSpeechRate(config.ttsSpeechRate.coerceIn(0.5f, 2.0f))
        engine.setPitch(config.ttsPitch.coerceIn(0.5f, 1.5f))

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, config.ttsVolume.coerceIn(0f, 1f))
        }
        val cleanSpeech = text
            .replace("```", " ")
            .replace("*", "")
            .replace("#", "")
            .take(900)
        engine.speak(cleanSpeech, TextToSpeech.QUEUE_FLUSH, params, "jarvis_${UUID.randomUUID()}")
    }

    fun interruptSpeaking() {
        runCatching { tts?.stop() }
        stopTtsAmplitudeAnimation()
    }

    fun stopAllVoiceActivity() {
        stopListening()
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
            while (_isSpeaking.value) {
                val wave = 0.35f + 0.52f * kotlin.math.abs(sin(tick)) * (0.6f + 0.4f * kotlin.math.abs(sin(tick * 2.3f)))
                _voiceAmplitude.value = wave.coerceIn(0.1f, 1.0f)
                tick += 0.42f
                delay(45L)
            }
        }
    }

    private fun stopTtsAmplitudeAnimation() {
        _isSpeaking.value = false
        ttsEnvelopeJob?.cancel()
        _voiceAmplitude.value = 0f
    }

    private fun mapSpeechError(errorCode: Int): String = when (errorCode) {
        SpeechRecognizer.ERROR_AUDIO -> "Lỗi thu âm từ microphone."
        SpeechRecognizer.ERROR_CLIENT -> "Đã hủy phiên thu âm."
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Thiếu quyền RECORD_AUDIO."
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
            "Mạng không ổn định khi nhận diện giọng nói. Hãy bật gói giọng nói ngoại tuyến hoặc nhập văn bản."
        SpeechRecognizer.ERROR_NO_MATCH -> "Không nhận diện được câu nói rõ ràng. Vui lòng thử lại."
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Bộ nhận diện đang bận, vui lòng đợi giây lát."
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Không phát hiện thấy giọng nói."
        else -> "Lỗi nhận diện giọng nói (mã $errorCode)."
    }
}
