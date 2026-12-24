package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import com.example.data.model.LanguageMode

/**
 * Lightweight main-thread wrapper around Android SpeechRecognizer.
 * Reuses the recognizer instance safely where supported, guards against silent hangs
 * with an inactivity watchdog, and tracks per-session IDs so stale callbacks are ignored.
 */
class VoiceInputManager(
    context: Context,
    private val onReady: () -> Unit,
    private val onAudioLevel: (Float) -> Unit,
    private val onSpeechStart: () -> Unit,
    private val onResult: (String) -> Unit,
    private val onNoSpeechTimeout: () -> Unit,
    private val onUnavailable: () -> Unit,
    private val onError: (Int) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var active = false
    private var sessionToken = 0

    private val readyWatchdog = Runnable {
        if (active) {
            Log.w(TAG, "SpeechRecognizer did not emit result/error in time; restarting cycle.")
            stopInternal(destroy = true)
            onNoSpeechTimeout()
        }
    }

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(appContext)

    fun startListening(languageMode: LanguageMode) {
        mainHandler.post {
            if (!isAvailable) {
                onUnavailable()
                return@post
            }
            stopInternal(destroy = false)
            val currentToken = ++sessionToken
            try {
                val sr = recognizer ?: SpeechRecognizer.createSpeechRecognizer(appContext).also {
                    it.setRecognitionListener(listener)
                    recognizer = it
                }
                active = true

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
                    )
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L)
                    putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 500L)
                    if (languageMode != LanguageMode.AUTO) {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageMode.bcp47Tag)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageMode.bcp47Tag)
                    }
                }
                mainHandler.removeCallbacks(readyWatchdog)
                mainHandler.postDelayed(readyWatchdog, LISTEN_WATCHDOG_MS)
                sr.startListening(intent)
                Log.d(TAG, "SpeechRecognizer listening started (session=$currentToken, lang=${languageMode.wireName})")
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start SpeechRecognizer", e)
                if (sessionToken == currentToken) {
                    stopInternal(destroy = true)
                    onError(SpeechRecognizer.ERROR_CLIENT)
                }
            }
        }
    }

    fun stopListening() {
        mainHandler.post {
            stopInternal(destroy = false)
        }
    }

    fun release() {
        mainHandler.post {
            stopInternal(destroy = true)
        }
    }

    private fun stopInternal(destroy: Boolean) {
        active = false
        sessionToken++
        mainHandler.removeCallbacks(readyWatchdog)
        val current = recognizer
        if (current != null) {
            try {
                current.cancel()
            } catch (_: Exception) {
            }
            if (destroy) {
                recognizer = null
                try {
                    current.destroy()
                } catch (_: Exception) {
                }
            }
        }
        onAudioLevel(0f)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (active) onReady()
        }

        override fun onBeginningOfSpeech() {
            if (!active) return
            mainHandler.removeCallbacks(readyWatchdog)
            mainHandler.postDelayed(readyWatchdog, LISTEN_WATCHDOG_MS)
            onSpeechStart()
        }

        override fun onRmsChanged(rmsdB: Float) {
            if (!active) return
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            onAudioLevel(normalized)
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            if (!active) return
            onAudioLevel(0f)
            mainHandler.removeCallbacks(readyWatchdog)
            mainHandler.postDelayed(readyWatchdog, RESULT_WAIT_WATCHDOG_MS)
        }

        override fun onError(error: Int) {
            if (!active) return
            Log.w(TAG, "SpeechRecognizer onError code=$error")
            val shouldDestroy = error == SpeechRecognizer.ERROR_CLIENT ||
                error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ||
                error == SpeechRecognizer.ERROR_AUDIO
            stopInternal(destroy = shouldDestroy)
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> onNoSpeechTimeout()
                else -> onError(error)
            }
        }

        override fun onResults(results: Bundle?) {
            if (!active) return
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val best = matches?.firstOrNull()?.trim().orEmpty()
            stopInternal(destroy = false)
            if (best.isNotEmpty()) {
                onResult(best)
            } else {
                onNoSpeechTimeout()
            }
        }

        override fun onPartialResults(partialResults: Bundle?) = Unit

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    companion object {
        private const val TAG = "VoiceInputManager"
        private const val LISTEN_WATCHDOG_MS = 12_000L
        private const val RESULT_WAIT_WATCHDOG_MS = 6_000L
    }
}
