package com.jarvis.android.voice

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.jarvis.android.core.model.JarvisLanguage
import com.jarvis.android.core.model.PersonalizationConfig
import com.jarvis.android.feature.voice.BilingualSpeechSegmenter
import com.jarvis.android.feature.voice.SpeechSegment
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import javax.inject.Inject
import javax.inject.Singleton

data class VerifiedVoiceStatus(
    val engineReady: Boolean = false,
    val selectedVietnameseVoice: String = "System Default (vi-VN)",
    val selectedEnglishVoice: String = "System Default (en-GB)",
    val hasVerifiedBritishVoice: Boolean = false,
    val hasVerifiedVietnameseVoice: Boolean = false
)

/**
 * Provider abstraction for JARVIS TTS engines so system/Google TTS or future neural TTS engines
 * can be swapped cleanly without changing application routing logic.
 */
interface TtsProvider {
    val isSpeaking: StateFlow<Boolean>
    val availableVoices: StateFlow<List<VoiceOption>>
    val verifiedStatus: StateFlow<VerifiedVoiceStatus>

    fun speak(
        text: String,
        primaryLanguage: JarvisLanguage,
        config: PersonalizationConfig,
        onCompleted: (() -> Unit)? = null
    )

    fun stop()
}

/**
 * Multi-Voice TTS Manager implementing the JARVIS Voice Personality:
 * - Separate Vietnamese (`vi-VN`) and mature male British English (`en-GB`) voice selection.
 * - Verifies actual installed device voices without faking unsupported accents.
 * - Faster, composed conversational pace (`1.15f` default) with deep resonant pitch tuning.
 * - Seamless mixed-language segment playback via [BilingualSpeechSegmenter] so English technical
 *   phrases inside Vietnamese responses are pronounced in English rather than Vietnamese phonetics.
 */
@Singleton
class MultiVoiceTtsManager @Inject constructor(
    @ApplicationContext private val context: Context
) : TtsProvider {

    private var tts: TextToSpeech? = null
    private var ready = false

    private val pendingQueue = ConcurrentLinkedQueue<QueuedUtterance>()
    @Volatile private var currentCompletionCallback: (() -> Unit)? = null

    private val _isSpeaking = MutableStateFlow(false)
    override val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<VoiceOption>>(emptyList())
    override val availableVoices: StateFlow<List<VoiceOption>> = _availableVoices.asStateFlow()

    private val _verifiedStatus = MutableStateFlow(VerifiedVoiceStatus())
    override val verifiedStatus: StateFlow<VerifiedVoiceStatus> = _verifiedStatus.asStateFlow()

    private data class QueuedUtterance(
        val id: String,
        val segment: SpeechSegment,
        val config: PersonalizationConfig,
        val isLastInBatch: Boolean
    )

    init {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ready = true
                inspectDeviceVoices()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        playNextSegmentOrFinish()
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        playNextSegmentOrFinish()
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        playNextSegmentOrFinish()
                    }
                })
            }
        }
    }

    private fun inspectDeviceVoices() {
        val engine = tts ?: return
        val rawVoices = runCatching { engine.voices.orEmpty() }.getOrDefault(emptySet())

        val mapped = rawVoices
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
            .sortedWith(
                compareBy(
                    { !it.localeTag.equals("en-GB", ignoreCase = true) && !it.localeTag.startsWith("vi", ignoreCase = true) },
                    { !it.isOfflineCapable },
                    { it.name }
                )
            )
        _availableVoices.value = mapped

        val bestVi = selectVietnameseVoice(rawVoices, "")
        val bestEn = selectBritishMaleVoice(rawVoices, "")
        val isBritish = bestEn?.locale?.country?.equals("GB", ignoreCase = true) == true

        _verifiedStatus.value = VerifiedVoiceStatus(
            engineReady = true,
            selectedVietnameseVoice = bestVi?.name ?: "vi-VN Default",
            selectedEnglishVoice = bestEn?.let { "${it.name} (${it.locale.toLanguageTag()})" } ?: "en Default",
            hasVerifiedBritishVoice = isBritish,
            hasVerifiedVietnameseVoice = bestVi != null
        )
    }

    override fun speak(
        text: String,
        primaryLanguage: JarvisLanguage,
        config: PersonalizationConfig,
        onCompleted: (() -> Unit)?
    ) {
        if (!ready || text.isBlank() || config.ttsVolume <= 0.01f) {
            onCompleted?.invoke()
            return
        }

        stop()
        currentCompletionCallback = onCompleted

        val segments = BilingualSpeechSegmenter.segment(text.take(1000), primaryLanguage)
        if (segments.isEmpty()) {
            onCompleted?.invoke()
            return
        }

        val batchPrefix = UUID.randomUUID().toString().take(8)
        segments.forEachIndexed { index, seg ->
            pendingQueue.add(
                QueuedUtterance(
                    id = "jarvis_${batchPrefix}_$index",
                    segment = seg,
                    config = config,
                    isLastInBatch = index == segments.lastIndex
                )
            )
        }
        playNextSegmentOrFinish()
    }

    private fun playNextSegmentOrFinish() {
        val next = pendingQueue.poll()
        val engine = tts
        if (next == null || engine == null) {
            _isSpeaking.value = false
            val cb = currentCompletionCallback
            currentCompletionCallback = null
            cb?.invoke()
            return
        }

        val rawVoices = runCatching { engine.voices.orEmpty() }.getOrDefault(emptySet())
        if (next.segment.language == JarvisLanguage.EN) {
            val enVoice = selectBritishMaleVoice(rawVoices, next.config.preferredEnglishVoiceName)
            if (enVoice != null) {
                runCatching { engine.voice = enVoice }
            } else {
                val ukAvail = engine.isLanguageAvailable(Locale.UK)
                engine.language = if (ukAvail >= TextToSpeech.LANG_AVAILABLE) Locale.UK else Locale.US
            }
            // Mature, composed, brisk British JARVIS delivery
            val enRate = next.config.ttsSpeechRate.coerceIn(0.85f, 1.85f)
            val enPitch = (next.config.ttsPitch * 0.96f).coerceIn(0.75f, 1.15f)
            engine.setSpeechRate(enRate)
            engine.setPitch(enPitch)
        } else {
            val viVoice = selectVietnameseVoice(rawVoices, next.config.preferredVoiceName)
            if (viVoice != null) {
                runCatching { engine.voice = viVoice }
            } else {
                engine.language = Locale("vi", "VN")
            }
            // Clear Vietnamese tone preservation with brisk conversational speed
            val viRate = next.config.ttsSpeechRate.coerceIn(0.85f, 1.85f)
            val viPitch = next.config.ttsPitch.coerceIn(0.82f, 1.15f)
            engine.setSpeechRate(viRate)
            engine.setPitch(viPitch)
        }

        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, next.config.ttsVolume.coerceIn(0f, 1f))
        }
        _isSpeaking.value = true
        engine.speak(next.segment.text, TextToSpeech.QUEUE_FLUSH, params, next.id)
    }

    override fun stop() {
        pendingQueue.clear()
        currentCompletionCallback = null
        runCatching { tts?.stop() }
        _isSpeaking.value = false
    }

    private fun selectBritishMaleVoice(voices: Set<Voice>, preferredName: String): Voice? {
        if (preferredName.isNotBlank()) {
            voices.firstOrNull { it.name == preferredName }?.let { return it }
        }
        val enVoices = voices.filter { it.locale?.language == "en" }
        val gbVoices = enVoices.filter { it.locale?.country.equals("GB", ignoreCase = true) }

        // 1. Offline British Male voices (Google TTS 'gbd', 'rjs', 'fis' or explicit 'male')
        gbVoices.firstOrNull { !it.isNetworkConnectionRequired && isMaleVoiceIdentifier(it.name) }?.let { return it }
        // 2. Any British Male voice
        gbVoices.firstOrNull { isMaleVoiceIdentifier(it.name) }?.let { return it }
        // 3. Any local British English voice
        gbVoices.firstOrNull { !it.isNetworkConnectionRequired }?.let { return it }
        // 4. Any British English voice
        gbVoices.firstOrNull()?.let { return it }
        // 5. Fallback to mature male English voice in any region
        enVoices.firstOrNull { !it.isNetworkConnectionRequired && isMaleVoiceIdentifier(it.name) }?.let { return it }
        return enVoices.firstOrNull()
    }

    private fun selectVietnameseVoice(voices: Set<Voice>, preferredName: String): Voice? {
        if (preferredName.isNotBlank()) {
            voices.firstOrNull { it.name == preferredName }?.let { return it }
        }
        val viVoices = voices.filter { it.locale?.language == "vi" }
        viVoices.firstOrNull { !it.isNetworkConnectionRequired && isMaleVoiceIdentifier(it.name) }?.let { return it }
        viVoices.firstOrNull { !it.isNetworkConnectionRequired }?.let { return it }
        return viVoices.firstOrNull()
    }

    private fun isMaleVoiceIdentifier(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return lower.contains("male") && !lower.contains("female") ||
            lower.contains("-gbd") ||
            lower.contains("-rjs") ||
            lower.contains("-iom") ||
            lower.contains("-vid") ||
            lower.contains("-vnm") ||
            lower.contains("-gft")
    }
}
