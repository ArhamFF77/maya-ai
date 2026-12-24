package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.data.model.MayaEmotion
import com.example.data.model.MayaSettings
import com.example.data.model.VoiceStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.sin

/**
 * Dual-engine expressive Anime Girl voice engine:
 * 1) ElevenLabs streaming REST API (when an API key is configured).
 *    Streamed audio plays from a temporary cache file that is immediately deleted after playback.
 * 2) Tuned built-in Android TextToSpeech fallback with emotional pitch/rate modulation,
 *    installed-voice safety checks, audio focus management, stale-utterance filtering,
 *    and automatic watchdog recovery so the live voice loop can never stall silently.
 */
class VoiceOutputManager(
    context: Context,
    private val scope: CoroutineScope,
    private val onReadyChanged: (Boolean) -> Unit,
    private val onEngineModeChanged: (usingElevenLabs: Boolean) -> Unit,
    private val onLipSyncLevel: (Float) -> Unit,
    private val onSpeakingStarted: () -> Unit,
    private val onSpeakingFinished: () -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var mediaPlayer: MediaPlayer? = null
    private var activeTempFile: File? = null
    private var lipSyncJob: Job? = null
    private var speakJob: Job? = null
    private var watchdogJob: Job? = null

    @Volatile
    private var activeUtteranceId: String? = null

    @Volatile
    private var speechFinishedSignaled = false

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    init {
        try {
            tts = TextToSpeech(appContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
                if (ttsReady) {
                    tts?.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    tts?.setOnUtteranceProgressListener(utteranceListener)
                } else {
                    Log.e(TAG, "TextToSpeech init failed with status=$status")
                }
                mainHandler.post { onReadyChanged(ttsReady) }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TextToSpeech", e)
            onReadyChanged(false)
        }
    }

    fun speak(
        text: String,
        languageCode: String,
        emotion: MayaEmotion,
        settings: MayaSettings,
        elevenLabsApiKey: String?
    ) {
        stopInternal(notifyFinished = false)
        val cleaned = sanitizeForSpeech(text)
        if (cleaned.isEmpty()) {
            onSpeakingFinished()
            return
        }

        val sessionId = "maya_${UUID.randomUUID()}"
        activeUtteranceId = sessionId
        speechFinishedSignaled = false

        speakJob = scope.launch {
            val useEleven = !elevenLabsApiKey.isNullOrBlank()
            if (useEleven) {
                val success = trySpeakWithElevenLabs(
                    sessionId = sessionId,
                    text = cleaned,
                    apiKey = elevenLabsApiKey,
                    voiceId = settings.elevenLabsVoiceId,
                    emotion = emotion,
                    speed = settings.voiceSpeed
                )
                if (success) return@launch
                if (activeUtteranceId != sessionId) return@launch
                Log.w(TAG, "ElevenLabs failed; falling back to Android TTS.")
            }
            withContext(Dispatchers.Main) {
                if (activeUtteranceId != sessionId) return@withContext
                onEngineModeChanged(false)
                speakWithAndroidTts(sessionId, cleaned, languageCode, emotion, settings)
            }
        }
    }

    private suspend fun trySpeakWithElevenLabs(
        sessionId: String,
        text: String,
        apiKey: String,
        voiceId: String,
        emotion: MayaEmotion,
        speed: Float
    ): Boolean = withContext(Dispatchers.IO) {
        val safeVoiceId = voiceId.trim().ifEmpty { MayaSettings.DEFAULT_ELEVENLABS_VOICE_ID }
        val stability = when (emotion) {
            MayaEmotion.EXCITEMENT, MayaEmotion.HAPPINESS -> 0.36
            MayaEmotion.SADNESS, MayaEmotion.LONELINESS, MayaEmotion.FEAR -> 0.62
            MayaEmotion.ANGER, MayaEmotion.STRESS -> 0.58
            else -> 0.45
        }
        val styleBoost = when (emotion) {
            MayaEmotion.EXCITEMENT, MayaEmotion.HAPPINESS -> 0.55
            MayaEmotion.SADNESS, MayaEmotion.LONELINESS -> 0.30
            else -> 0.38
        }

        val payload = JSONObject().apply {
            put("text", text)
            put("model_id", "eleven_multilingual_v2")
            put(
                "voice_settings",
                JSONObject().apply {
                    put("stability", stability)
                    put("similarity_boost", 0.78)
                    put("style", styleBoost)
                    put("use_speaker_boost", true)
                    put("speed", speed.coerceIn(0.7f, 1.2f))
                }
            )
        }

        val url = "https://api.elevenlabs.io/v1/text-to-speech/$safeVoiceId/stream"
        val request = Request.Builder()
            .url(url)
            .addHeader("xi-api-key", apiKey)
            .addHeader("Accept", "audio/mpeg")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        var tempFile: File? = null
        try {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "ElevenLabs HTTP ${response.code}")
                    return@withContext false
                }
                val body = response.body ?: return@withContext false
                tempFile = File(appContext.cacheDir, "maya_tts_${UUID.randomUUID()}.mp3")
                body.byteStream().use { input ->
                    tempFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }

            val fileToPlay = tempFile ?: return@withContext false
            if (fileToPlay.length() == 0L || activeUtteranceId != sessionId) {
                fileToPlay.delete()
                return@withContext false
            }

            withContext(Dispatchers.Main) {
                if (activeUtteranceId == sessionId) {
                    playTempAudioFile(sessionId, fileToPlay, text.length)
                } else {
                    fileToPlay.delete()
                }
            }
            true
        } catch (e: Exception) {
            Log.w(TAG, "ElevenLabs streaming TTS error", e)
            tempFile?.delete()
            false
        }
    }

    private fun playTempAudioFile(sessionId: String, file: File, textLength: Int) {
        cleanupMediaPlayer()
        activeTempFile = file
        try {
            requestSpeechAudioFocus()
            onEngineModeChanged(true)
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANT)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnPreparedListener { mp ->
                    if (activeUtteranceId != sessionId) return@setOnPreparedListener
                    onSpeakingStarted()
                    startLipSyncPulse(active = true)
                    val safeDurationMs = (mp.duration.takeIf { it > 0 }?.toLong() ?: estimateSpeechDurationMs(textLength)) + 4000L
                    startWatchdog(sessionId, safeDurationMs)
                    mp.start()
                }
                setOnCompletionListener {
                    finishSpeechCycle(sessionId)
                }
                setOnErrorListener { _, what, extra ->
                    Log.w(TAG, "MediaPlayer error what=$what extra=$extra")
                    finishSpeechCycle(sessionId)
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
            startWatchdog(sessionId, estimateSpeechDurationMs(textLength) + 8000L)
        } catch (e: Exception) {
            Log.e(TAG, "MediaPlayer playback failed", e)
            finishSpeechCycle(sessionId)
        }
    }

    private fun speakWithAndroidTts(
        sessionId: String,
        text: String,
        languageCode: String,
        emotion: MayaEmotion,
        settings: MayaSettings
    ) {
        val engine = tts
        if (!ttsReady || engine == null) {
            Log.w(TAG, "Android TTS not ready; finishing cycle so listening resumes.")
            finishSpeechCycle(sessionId)
            return
        }

        requestSpeechAudioFocus()
        applyBestInstalledLanguage(engine, languageCode)

        val (stylePitchOffset, styleRateMultiplier) = when (settings.voiceStyle) {
            VoiceStyle.CUTE -> 0.06f to 1.02f
            VoiceStyle.CALM -> -0.08f to 0.90f
            VoiceStyle.ENERGETIC -> 0.12f to 1.10f
        }
        val (emotionPitchOffset, emotionRateMultiplier) = when (emotion) {
            MayaEmotion.HAPPINESS -> 0.08f to 1.06f
            MayaEmotion.EXCITEMENT -> 0.14f to 1.12f
            MayaEmotion.SADNESS, MayaEmotion.LONELINESS -> -0.07f to 0.86f
            MayaEmotion.ANGER, MayaEmotion.STRESS -> -0.06f to 0.90f
            MayaEmotion.FEAR -> -0.04f to 0.92f
            MayaEmotion.CONFUSION -> 0.04f to 0.96f
            MayaEmotion.NEUTRAL -> 0.0f to 1.0f
        }

        val finalPitch = (settings.voicePitch + stylePitchOffset + emotionPitchOffset).coerceIn(0.75f, 1.55f)
        val finalRate = (settings.voiceSpeed * styleRateMultiplier * emotionRateMultiplier).coerceIn(0.65f, 1.45f)

        engine.setPitch(finalPitch)
        engine.setSpeechRate(finalRate)

        val result = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, sessionId)
        if (result == TextToSpeech.ERROR) {
            Log.w(TAG, "TTS speak() returned ERROR; retrying with Locale.US fallback.")
            engine.language = Locale.US
            val retryResult = engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, sessionId)
            if (retryResult == TextToSpeech.ERROR) {
                Log.e(TAG, "TTS fallback speak() also failed.")
                finishSpeechCycle(sessionId)
                return
            }
        }

        // Start speaking UI/lip-sync safety watchdog in case an OEM TTS engine drops onStart/onDone.
        startWatchdog(sessionId, estimateSpeechDurationMs(text.length) + 6000L)
    }

    private fun applyBestInstalledLanguage(engine: TextToSpeech, languageCode: String) {
        val candidates = when (languageCode.lowercase()) {
            "ur" -> listOf(
                Locale.Builder().setLanguage("ur").setRegion("PK").build(),
                Locale.Builder().setLanguage("hi").setRegion("IN").build(),
                Locale.Builder().setLanguage("en").setRegion("IN").build(),
                Locale.US
            )
            "hi" -> listOf(
                Locale.Builder().setLanguage("hi").setRegion("IN").build(),
                Locale.Builder().setLanguage("en").setRegion("IN").build(),
                Locale.US
            )
            "ja" -> listOf(Locale.JAPAN, Locale.US)
            else -> listOf(Locale.US)
        }

        var selected: Locale = Locale.US
        for (locale in candidates) {
            val status = try {
                engine.setLanguage(locale)
            } catch (_: Exception) {
                TextToSpeech.LANG_NOT_SUPPORTED
            }
            if (status >= TextToSpeech.LANG_AVAILABLE) {
                selected = locale
                break
            }
        }
        preferSweetInstalledFemaleVoice(engine, selected)
    }

    private fun preferSweetInstalledFemaleVoice(engine: TextToSpeech, locale: Locale) {
        try {
            val matching = engine.voices
                ?.filter { voice ->
                    voice.locale.language.equals(locale.language, ignoreCase = true) &&
                        !voice.isNetworkConnectionRequired &&
                        voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true
                }
                .orEmpty()
            val femaleCandidate = matching.firstOrNull { voice ->
                val name = voice.name.lowercase()
                "female" in name || "wavenet-a" in name || "wavenet-c" in name ||
                    "sfg" in name || "tpf" in name || "iob" in name || "iom" in name ||
                    "ena" in name || "kss" in name || "cmm" in name
            } ?: matching.firstOrNull()
            if (femaleCandidate != null) {
                engine.voice = femaleCandidate
            }
        } catch (_: Exception) {
            // Keep engine default voice safely if OEM voice enumeration fails.
        }
    }

    private val utteranceListener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String?) {
            mainHandler.post {
                if (utteranceId == null || utteranceId != activeUtteranceId) return@post
                onSpeakingStarted()
                startLipSyncPulse(active = true)
            }
        }

        override fun onDone(utteranceId: String?) {
            mainHandler.post {
                if (utteranceId != null && utteranceId != activeUtteranceId) return@post
                finishSpeechCycle(utteranceId ?: activeUtteranceId)
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String?) {
            mainHandler.post {
                if (utteranceId != null && utteranceId != activeUtteranceId) return@post
                finishSpeechCycle(utteranceId ?: activeUtteranceId)
            }
        }

        override fun onError(utteranceId: String?, errorCode: Int) {
            Log.w(TAG, "TTS utterance error code=$errorCode id=$utteranceId")
            mainHandler.post {
                if (utteranceId != null && utteranceId != activeUtteranceId) return@post
                finishSpeechCycle(utteranceId ?: activeUtteranceId)
            }
        }
    }

    private fun startWatchdog(sessionId: String, timeoutMs: Long) {
        watchdogJob?.cancel()
        watchdogJob = scope.launch(Dispatchers.Main) {
            delay(timeoutMs.coerceIn(4000L, 45000L))
            if (activeUtteranceId == sessionId && !speechFinishedSignaled) {
                Log.w(TAG, "Speech watchdog fired for $sessionId; resuming voice loop.")
                finishSpeechCycle(sessionId)
            }
        }
    }

    private fun estimateSpeechDurationMs(charCount: Int): Long =
        (charCount * 85L).coerceIn(2500L, 35000L)

    private fun startLipSyncPulse(active: Boolean) {
        lipSyncJob?.cancel()
        if (!active) {
            onLipSyncLevel(0f)
            return
        }
        lipSyncJob = scope.launch(Dispatchers.Main) {
            var tick = 0f
            while (isActive) {
                val wave = (0.45f + 0.35f * sin(tick * 2.1f) + 0.2f * sin(tick * 4.7f))
                    .coerceIn(0.12f, 1f)
                onLipSyncLevel(wave)
                tick += 0.35f
                delay(55L)
            }
        }
    }

    private fun finishSpeechCycle(sessionId: String?) {
        if (sessionId != null && sessionId != activeUtteranceId) return
        if (speechFinishedSignaled) return
        speechFinishedSignaled = true
        activeUtteranceId = null
        watchdogJob?.cancel()
        watchdogJob = null
        startLipSyncPulse(active = false)
        cleanupMediaPlayer()
        abandonSpeechAudioFocus()
        onSpeakingFinished()
    }

    private fun requestSpeechAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener { }
                    .build()
                audioFocusRequest = req
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            }
        } catch (_: Exception) {
        }
    }

    private fun abandonSpeechAudioFocus() {
        val am = audioManager ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
                audioFocusRequest = null
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(null)
            }
        } catch (_: Exception) {
        }
    }

    private fun cleanupMediaPlayer() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        activeTempFile?.let { file ->
            if (file.exists()) file.delete()
        }
        activeTempFile = null
    }

    fun stop() {
        stopInternal(notifyFinished = false)
    }

    private fun stopInternal(notifyFinished: Boolean) {
        activeUtteranceId = null
        speechFinishedSignaled = true
        speakJob?.cancel()
        speakJob = null
        watchdogJob?.cancel()
        watchdogJob = null
        startLipSyncPulse(active = false)
        cleanupMediaPlayer()
        abandonSpeechAudioFocus()
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        if (notifyFinished) {
            onSpeakingFinished()
        }
    }

    fun release() {
        stopInternal(notifyFinished = false)
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        ttsReady = false
    }

    private fun sanitizeForSpeech(input: String): String =
        input
            .replace(Regex("[*_`#~]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()

    companion object {
        private const val TAG = "VoiceOutputManager"
    }
}
