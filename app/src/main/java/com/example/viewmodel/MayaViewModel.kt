package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.ai.AiErrorKind
import com.example.ai.MayaBrain
import com.example.data.memory.MayaMemoryDatabase
import com.example.data.memory.MemoryRepository
import com.example.data.model.LanguageMode
import com.example.data.model.MayaAiResponse
import com.example.data.model.MayaEmotion
import com.example.data.model.MayaExpression
import com.example.data.model.MayaUiState
import com.example.data.model.PendingAction
import com.example.data.model.VoiceCommand
import com.example.data.model.VoiceState
import com.example.data.model.VoiceStyle
import com.example.data.preferences.SettingsRepository
import com.example.vision.EmotionCameraAnalyzer
import com.example.voice.VoiceInputManager
import com.example.voice.VoiceOutputManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MayaViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val settingsRepository = SettingsRepository(appContext)
    private val memoryRepository = MemoryRepository(
        MayaMemoryDatabase.getInstance(appContext).memoryDao()
    )
    private val mayaBrain = MayaBrain()
    private val cameraAnalyzer = EmotionCameraAnalyzer(appContext)

    private val _uiState = MutableStateFlow(MayaUiState())
    val uiState: StateFlow<MayaUiState> = _uiState.asStateFlow()

    private var aiJob: Job? = null
    private var noticeJob: Job? = null
    private var autoResumeJob: Job? = null
    private var pendingCommandAfterSpeech: (() -> Unit)? = null
    private var lifecycleOwnerRef: LifecycleOwner? = null
    private var hasGreetedThisSession = false
    private var lastExpressionBeforeSpeaking: MayaExpression = MayaExpression.NEUTRAL
    private var consecutiveEmptyCycles = 0

    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _uiState.update { it.copy(isOnline = true) }
        }

        override fun onLost(network: Network) {
            _uiState.update { it.copy(isOnline = checkIsOnline()) }
        }
    }

    private val voiceOutput = VoiceOutputManager(
        context = appContext,
        scope = viewModelScope,
        onReadyChanged = { ready ->
            _uiState.update { it.copy(ttsReady = ready) }
        },
        onEngineModeChanged = { usingEleven ->
            _uiState.update { it.copy(usingElevenLabs = usingEleven) }
        },
        onLipSyncLevel = { level ->
            _uiState.update { state ->
                if (state.settings.lipSyncEnabled) state.copy(lipSyncPulse = level)
                else state.copy(lipSyncPulse = 0f)
            }
        },
        onSpeakingStarted = {
            _uiState.update {
                lastExpressionBeforeSpeaking = it.activeExpression
                it.copy(
                    voiceState = VoiceState.SPEAKING,
                    activeExpression = if (it.activeExpression == MayaExpression.NEUTRAL) {
                        MayaExpression.SPEAKING
                    } else {
                        it.activeExpression
                    },
                    errorMessageRes = null
                )
            }
        },
        onSpeakingFinished = {
            handleSpeechCompleted()
        }
    )

    private val voiceInput = VoiceInputManager(
        context = appContext,
        onReady = {
            _uiState.update {
                it.copy(
                    voiceState = VoiceState.LISTENING,
                    errorMessageRes = null,
                    lipSyncPulse = 0f
                )
            }
        },
        onAudioLevel = { level ->
            _uiState.update { it.copy(audioLevel = level) }
        },
        onSpeechStart = {
            // Ensure avatar looks attentive while user speaks.
            _uiState.update {
                it.copy(
                    voiceState = VoiceState.LISTENING,
                    activeExpression = MayaExpression.NEUTRAL
                )
            }
        },
        onResult = { spokenText ->
            handleRecognizedSpeech(spokenText)
        },
        onNoSpeechTimeout = {
            handleNoSpeechTimeout()
        },
        onUnavailable = {
            _uiState.update {
                it.copy(
                    voiceState = VoiceState.ERROR,
                    isLiveModeActive = false,
                    audioLevel = 0f,
                    errorMessageRes = R.string.error_speech_unavailable
                )
            }
        },
        onError = { code ->
            Log.w(TAG, "SpeechRecognizer error code=$code")
            if (code == SpeechRecognizer.ERROR_NETWORK || code == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) {
                _uiState.update {
                    it.copy(
                        voiceState = VoiceState.ERROR,
                        audioLevel = 0f,
                        isLiveModeActive = false,
                        errorMessageRes = R.string.error_network
                    )
                }
            } else if (code == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                _uiState.update {
                    it.copy(
                        voiceState = VoiceState.ERROR,
                        audioLevel = 0f,
                        isLiveModeActive = false,
                        errorMessageRes = R.string.error_mic_permission
                    )
                }
            } else {
                handleNoSpeechTimeout()
            }
        }
    )

    init {
        _uiState.update { it.copy(isOnline = checkIsOnline()) }
        registerNetworkCallback()

        viewModelScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                _uiState.update { it.copy(settings = settings) }
            }
        }

        viewModelScope.launch {
            memoryRepository.factCount.collect { count ->
                _uiState.update { it.copy(memoryCount = count) }
            }
        }
    }

    fun attachLifecycleOwner(owner: LifecycleOwner) {
        lifecycleOwnerRef = owner
        if (_uiState.value.settings.cameraEmotionEnabled) {
            cameraAnalyzer.bind(owner)
        }
    }

    fun detachLifecycleOwner() {
        cameraAnalyzer.unbind()
        lifecycleOwnerRef = null
    }

    fun onMicButtonTapped(hasMicPermission: Boolean) {
        if (!hasMicPermission) {
            _uiState.update { it.copy(showMicPermissionRationale = true) }
            return
        }

        val current = _uiState.value
        when (current.voiceState) {
            VoiceState.SPEAKING -> {
                // Speech interruption (barge-in): cut off Maya immediately and listen!
                interruptAndListen()
            }
            VoiceState.LISTENING -> {
                // Toggle pause/mute when user taps while listening
                stopListeningKeepMode()
            }
            VoiceState.PROCESSING -> {
                // Cancel in-flight request and let user speak again
                aiJob?.cancel()
                startListeningCycle()
            }
            VoiceState.MUTED -> {
                _uiState.update { it.copy(isMuted = false) }
                startListeningCycle()
            }
            VoiceState.AWAITING_CONFIRMATION -> {
                startListeningCycle()
            }
            VoiceState.IDLE, VoiceState.ERROR -> {
                consecutiveEmptyCycles = 0
                _uiState.update {
                    it.copy(
                        isLiveModeActive = true,
                        isMuted = false,
                        errorMessageRes = null
                    )
                }
                if (!hasGreetedThisSession && current.ttsReady) {
                    hasGreetedThisSession = true
                    val greeting = buildGreeting(current.settings.languageMode)
                    _uiState.update {
                        it.copy(
                            activeEmotion = MayaEmotion.HAPPINESS,
                            activeExpression = MayaExpression.HAPPY
                        )
                    }
                    voiceOutput.speak(
                        text = greeting,
                        languageCode = current.settings.languageMode.wireName.takeUnless { it == "auto" } ?: "en",
                        emotion = MayaEmotion.HAPPINESS,
                        settings = current.settings,
                        elevenLabsApiKey = settingsRepository.getElevenLabsApiKey()
                    )
                } else {
                    startListeningCycle()
                }
            }
        }
    }

    fun onMicPermissionResult(granted: Boolean) {
        _uiState.update { it.copy(showMicPermissionRationale = false) }
        if (granted) {
            onMicButtonTapped(hasMicPermission = true)
        } else {
            _uiState.update {
                it.copy(
                    voiceState = VoiceState.ERROR,
                    errorMessageRes = R.string.error_mic_permission
                )
            }
        }
    }

    fun onCameraPermissionResult(granted: Boolean) {
        if (granted) {
            viewModelScope.launch {
                settingsRepository.setCameraEmotionEnabled(true)
            }
            lifecycleOwnerRef?.let { cameraAnalyzer.bind(it) }
            showTransientNotice(R.string.status_camera_active)
        } else {
            viewModelScope.launch {
                settingsRepository.setCameraEmotionEnabled(false)
            }
            cameraAnalyzer.unbind()
            showTransientNotice(R.string.error_camera_permission)
        }
    }

    fun toggleMute() {
        val currentlyMuted = _uiState.value.isMuted
        if (!currentlyMuted) {
            autoResumeJob?.cancel()
            voiceInput.stopListening()
            _uiState.update {
                it.copy(
                    isMuted = true,
                    audioLevel = 0f,
                    voiceState = if (it.voiceState == VoiceState.SPEAKING) VoiceState.SPEAKING else VoiceState.MUTED
                )
            }
        } else {
            _uiState.update { it.copy(isMuted = false) }
            if (_uiState.value.isLiveModeActive && _uiState.value.voiceState != VoiceState.SPEAKING) {
                startListeningCycle()
            } else {
                _uiState.update { it.copy(voiceState = VoiceState.IDLE) }
            }
        }
    }

    fun interruptAndListen() {
        autoResumeJob?.cancel()
        pendingCommandAfterSpeech = null
        voiceOutput.stop()
        _uiState.update {
            it.copy(
                isMuted = false,
                isLiveModeActive = true,
                lipSyncPulse = 0f,
                errorMessageRes = null
            )
        }
        startListeningCycle()
    }

    fun stopLiveMode() {
        autoResumeJob?.cancel()
        aiJob?.cancel()
        pendingCommandAfterSpeech = null
        voiceInput.stopListening()
        voiceOutput.stop()
        _uiState.update {
            it.copy(
                voiceState = VoiceState.IDLE,
                isLiveModeActive = false,
                isMuted = false,
                audioLevel = 0f,
                lipSyncPulse = 0f,
                pendingAction = null,
                errorMessageRes = null,
                activeExpression = MayaExpression.NEUTRAL
            )
        }
    }

    fun confirmPendingAction() {
        val action = _uiState.value.pendingAction ?: return
        _uiState.update { it.copy(pendingAction = null) }
        executeSensitiveAction(action)
    }

    fun cancelPendingAction() {
        _uiState.update {
            it.copy(
                pendingAction = null,
                activeExpression = MayaExpression.NEUTRAL
            )
        }
        val state = _uiState.value
        speakSystemLine(
            when (state.activeLanguageCode) {
                "ur" -> "ٹھیک ہے، میں نے منسوخ کر دیا۔"
                "hi" -> "ठीक है, मैंने रद्द कर दिया।"
                "ja" -> "わかりました、キャンセルしました。"
                else -> "Okay, cancelled!"
            },
            state.activeLanguageCode,
            MayaEmotion.NEUTRAL
        )
    }

    fun openSettings() {
        _uiState.update { it.copy(showSettings = true) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(showSettings = false) }
    }

    fun setVoiceStyle(style: VoiceStyle) {
        viewModelScope.launch { settingsRepository.setVoiceStyle(style) }
    }

    fun setVoiceSpeed(speed: Float) {
        viewModelScope.launch { settingsRepository.setVoiceSpeed(speed) }
    }

    fun setVoicePitch(pitch: Float) {
        viewModelScope.launch { settingsRepository.setVoicePitch(pitch) }
    }

    fun setLanguageMode(mode: LanguageMode) {
        viewModelScope.launch { settingsRepository.setLanguageMode(mode) }
    }

    fun setLiveAutoResume(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setLiveAutoResume(enabled) }
    }

    fun setLipSyncEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setLipSyncEnabled(enabled) }
    }

    fun setMemoryEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setMemoryEnabled(enabled) }
        if (!enabled) showTransientNotice(R.string.status_memory_paused)
    }

    fun setCameraEmotionEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setCameraEmotionEnabled(enabled) }
        if (enabled) {
            lifecycleOwnerRef?.let { cameraAnalyzer.bind(it) }
        } else {
            cameraAnalyzer.unbind()
        }
    }

    fun saveElevenLabsConfig(apiKey: String, voiceId: String) {
        if (apiKey.isNotBlank()) {
            settingsRepository.saveElevenLabsApiKey(apiKey)
            showTransientNotice(R.string.settings_key_saved)
        }
        viewModelScope.launch {
            settingsRepository.setElevenLabsVoiceId(voiceId)
        }
    }

    fun clearElevenLabsKey() {
        settingsRepository.clearElevenLabsApiKey()
    }

    fun testVoiceOutput() {
        val state = _uiState.value
        val sampleLine = buildGreeting(state.settings.languageMode)
        val lang = state.settings.languageMode.wireName.takeUnless { it == "auto" } ?: "en"
        _uiState.update {
            it.copy(
                activeEmotion = MayaEmotion.HAPPINESS,
                activeExpression = MayaExpression.HAPPY,
                errorMessageRes = null
            )
        }
        voiceOutput.speak(
            text = sampleLine,
            languageCode = lang,
            emotion = MayaEmotion.HAPPINESS,
            settings = state.settings,
            elevenLabsApiKey = settingsRepository.getElevenLabsApiKey()
        )
    }

    fun clearAllMemory() {
        viewModelScope.launch {
            memoryRepository.clearAllMemory()
            showTransientNotice(R.string.settings_memory_cleared)
        }
    }

    private fun stopListeningKeepMode() {
        autoResumeJob?.cancel()
        voiceInput.stopListening()
        _uiState.update {
            it.copy(
                voiceState = VoiceState.IDLE,
                isLiveModeActive = false,
                audioLevel = 0f
            )
        }
    }

    private fun startListeningCycle() {
        if (_uiState.value.isMuted) {
            _uiState.update { it.copy(voiceState = VoiceState.MUTED, audioLevel = 0f) }
            return
        }
        autoResumeJob?.cancel()
        _uiState.update {
            it.copy(
                voiceState = VoiceState.LISTENING,
                errorMessageRes = null,
                lipSyncPulse = 0f
            )
        }
        voiceInput.startListening(_uiState.value.settings.languageMode)
    }

    private fun handleNoSpeechTimeout() {
        val state = _uiState.value
        if (state.isLiveModeActive && state.settings.liveAutoResume && !state.isMuted) {
            consecutiveEmptyCycles++
            if (consecutiveEmptyCycles > MAX_CONSECUTIVE_EMPTY_RETRIES) {
                consecutiveEmptyCycles = 0
                _uiState.update {
                    it.copy(
                        voiceState = VoiceState.IDLE,
                        isLiveModeActive = false,
                        audioLevel = 0f
                    )
                }
                return
            }
            val backoffMs = if (consecutiveEmptyCycles <= 2) 850L else 1250L
            autoResumeJob?.cancel()
            autoResumeJob = viewModelScope.launch {
                delay(backoffMs)
                val latest = _uiState.value
                if (latest.isLiveModeActive && !latest.isMuted && latest.voiceState != VoiceState.SPEAKING) {
                    startListeningCycle()
                }
            }
        } else {
            _uiState.update {
                it.copy(
                    voiceState = if (state.isMuted) VoiceState.MUTED else VoiceState.IDLE,
                    audioLevel = 0f
                )
            }
        }
    }

    private fun handleRecognizedSpeech(spokenText: String) {
        consecutiveEmptyCycles = 0
        val state = _uiState.value
        if (!checkIsOnline()) {
            _uiState.update {
                it.copy(
                    voiceState = VoiceState.ERROR,
                    isOnline = false,
                    isLiveModeActive = false,
                    audioLevel = 0f,
                    errorMessageRes = R.string.error_network
                )
            }
            speakSystemLine(
                buildErrorSpeech(state.activeLanguageCode, AiErrorKind.NETWORK),
                state.activeLanguageCode,
                MayaEmotion.SADNESS
            )
            return
        }

        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    voiceState = VoiceState.PROCESSING,
                    activeExpression = MayaExpression.THINKING,
                    audioLevel = 0f,
                    errorMessageRes = null
                )
            }

            try {
                val facts = if (state.settings.memoryEnabled) memoryRepository.getRecentFacts() else emptyList()
                val turns = if (state.settings.memoryEnabled) memoryRepository.getRecentTurns(6) else emptyList()
                val pendingLabel = when (val pending = state.pendingAction) {
                    PendingAction.ClearMemory -> "clear all saved memory"
                    is PendingAction.OpenYouTube -> "open YouTube (${pending.query})"
                    is PendingAction.WebSearch -> "web search (${pending.query})"
                    null -> null
                }
                val facialSnapshot = if (state.settings.cameraEmotionEnabled) {
                    cameraAnalyzer.consumeLatestSnapshot()
                } else {
                    null
                }

                val response = try {
                    mayaBrain.respond(
                        userUtterance = spokenText,
                        preferredLanguage = state.settings.languageMode,
                        voiceStyle = state.settings.voiceStyle,
                        memoryEnabled = state.settings.memoryEnabled,
                        memoryFacts = facts,
                        recentTurns = turns,
                        pendingConfirmationLabel = pendingLabel,
                        facialSnapshot = facialSnapshot
                    )
                } finally {
                    facialSnapshot?.recycle()
                }

                applyAiResponse(spokenText, response)
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini timeout", e)
                val lang = _uiState.value.activeLanguageCode
                _uiState.update {
                    it.copy(
                        voiceState = VoiceState.ERROR,
                        activeEmotion = MayaEmotion.SADNESS,
                        activeExpression = MayaExpression.SAD,
                        errorMessageRes = R.string.error_timeout
                    )
                }
                speakSystemLine(buildErrorSpeech(lang, AiErrorKind.TIMEOUT), lang, MayaEmotion.SADNESS)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val kind = MayaBrain.classifyError(e)
                Log.e(TAG, "Gemini AI call failed (kind=$kind)", e)
                val lang = _uiState.value.activeLanguageCode
                val errorRes = when (kind) {
                    AiErrorKind.APP_CHECK_403 -> R.string.error_app_check
                    AiErrorKind.QUOTA_429 -> R.string.error_quota
                    AiErrorKind.MODEL_ERROR -> R.string.error_model
                    AiErrorKind.NETWORK -> R.string.error_network
                    AiErrorKind.TIMEOUT -> R.string.error_timeout
                    AiErrorKind.GENERIC -> R.string.error_ai_generic
                }
                _uiState.update {
                    it.copy(
                        voiceState = VoiceState.ERROR,
                        isLiveModeActive = if (kind == AiErrorKind.APP_CHECK_403) false else it.isLiveModeActive,
                        activeEmotion = MayaEmotion.SADNESS,
                        activeExpression = MayaExpression.SAD,
                        errorMessageRes = errorRes
                    )
                }
                speakSystemLine(buildErrorSpeech(lang, kind), lang, MayaEmotion.SADNESS)
            }
        }
    }

    private suspend fun applyAiResponse(userUtterance: String, response: MayaAiResponse) {
        val current = _uiState.value
        val activeLang = response.detectedLanguage.lowercase().ifBlank { "en" }

        if (current.settings.memoryEnabled && response.spokenReply.isNotBlank()) {
            memoryRepository.saveTurn(
                language = activeLang,
                userEmotion = response.userEmotion.wireName,
                userUtterance = userUtterance,
                mayaReply = response.spokenReply
            )
        }

        _uiState.update {
            it.copy(
                activeEmotion = response.userEmotion,
                activeExpression = response.mayaExpression,
                activeLanguageCode = activeLang
            )
        }

        pendingCommandAfterSpeech = null
        var replyToSpeak = response.spokenReply

        when (response.command) {
            VoiceCommand.NONE -> Unit

            VoiceCommand.TELL_TIME -> {
                if (replyToSpeak.isBlank()) {
                    val time = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
                    replyToSpeak = when (activeLang) {
                        "ur" -> "ابھی وقت $time ہے۔"
                        "hi" -> "अभी समय $time है।"
                        "ja" -> "今は $time です。"
                        else -> "It is $time right now."
                    }
                }
            }

            VoiceCommand.REMEMBER -> {
                if (current.settings.memoryEnabled && response.commandArg.isNotBlank()) {
                    memoryRepository.rememberFact(response.commandArg)
                }
            }

            VoiceCommand.FORGET -> {
                memoryRepository.forgetLatestFact()
            }

            VoiceCommand.STOP_MEMORY -> {
                settingsRepository.setMemoryEnabled(false)
                showTransientNotice(R.string.status_memory_paused)
            }

            VoiceCommand.START_MEMORY -> {
                settingsRepository.setMemoryEnabled(true)
            }

            VoiceCommand.CLEAR_MEMORY -> {
                _uiState.update { it.copy(pendingAction = PendingAction.ClearMemory) }
            }

            VoiceCommand.OPEN_YOUTUBE -> {
                val action = PendingAction.OpenYouTube(response.commandArg)
                if (response.needsConfirmation || current.pendingAction == null) {
                    _uiState.update { it.copy(pendingAction = action) }
                } else {
                    pendingCommandAfterSpeech = { launchYouTube(response.commandArg) }
                }
            }

            VoiceCommand.WEB_SEARCH -> {
                val action = PendingAction.WebSearch(response.commandArg.ifBlank { userUtterance })
                _uiState.update { it.copy(pendingAction = action) }
            }

            VoiceCommand.CONFIRM_YES -> {
                val pending = current.pendingAction
                if (pending != null) {
                    _uiState.update { it.copy(pendingAction = null) }
                    pendingCommandAfterSpeech = { executeSensitiveAction(pending) }
                }
            }

            VoiceCommand.CONFIRM_NO -> {
                _uiState.update { it.copy(pendingAction = null) }
            }

            VoiceCommand.CHANGE_VOICE_CUTE -> settingsRepository.setVoiceStyle(VoiceStyle.CUTE)
            VoiceCommand.CHANGE_VOICE_CALM -> settingsRepository.setVoiceStyle(VoiceStyle.CALM)
            VoiceCommand.CHANGE_VOICE_ENERGETIC -> settingsRepository.setVoiceStyle(VoiceStyle.ENERGETIC)

            VoiceCommand.SPEED_UP -> {
                settingsRepository.setVoiceSpeed((current.settings.voiceSpeed + 0.12f).coerceAtMost(1.35f))
            }

            VoiceCommand.SLOW_DOWN -> {
                settingsRepository.setVoiceSpeed((current.settings.voiceSpeed - 0.12f).coerceAtLeast(0.70f))
            }

            VoiceCommand.TOGGLE_CAMERA -> {
                val next = !current.settings.cameraEmotionEnabled
                if (next) {
                    _uiState.update { it.copy(showCameraPermissionNotice = true) }
                } else {
                    setCameraEmotionEnabled(false)
                }
            }

            VoiceCommand.STOP_LISTENING,
            VoiceCommand.TURN_OFF_LIVE -> {
                _uiState.update { it.copy(isLiveModeActive = false) }
                pendingCommandAfterSpeech = {
                    _uiState.update { it.copy(voiceState = VoiceState.IDLE, activeExpression = MayaExpression.NEUTRAL) }
                }
            }
        }

        if (replyToSpeak.isNotBlank()) {
            voiceOutput.speak(
                text = replyToSpeak,
                languageCode = activeLang,
                emotion = response.userEmotion,
                settings = _uiState.value.settings,
                elevenLabsApiKey = settingsRepository.getElevenLabsApiKey()
            )
        } else {
            handleSpeechCompleted()
        }
    }

    fun consumeCameraPermissionNotice() {
        _uiState.update { it.copy(showCameraPermissionNotice = false) }
    }

    private fun handleSpeechCompleted() {
        val deferred = pendingCommandAfterSpeech
        pendingCommandAfterSpeech = null
        deferred?.invoke()

        val state = _uiState.value
        if (state.pendingAction != null) {
            _uiState.update {
                it.copy(
                    voiceState = VoiceState.AWAITING_CONFIRMATION,
                    lipSyncPulse = 0f
                )
            }
            if (state.isLiveModeActive && state.settings.liveAutoResume && !state.isMuted) {
                scheduleAutoResume()
            }
            return
        }

        if (state.isLiveModeActive && state.settings.liveAutoResume && !state.isMuted) {
            _uiState.update { it.copy(lipSyncPulse = 0f) }
            scheduleAutoResume()
        } else {
            _uiState.update {
                it.copy(
                    voiceState = if (state.isMuted) VoiceState.MUTED else VoiceState.IDLE,
                    lipSyncPulse = 0f,
                    activeExpression = if (it.activeExpression == MayaExpression.SPEAKING) {
                        lastExpressionBeforeSpeaking.takeUnless { expr -> expr == MayaExpression.SPEAKING }
                            ?: MayaExpression.NEUTRAL
                    } else {
                        it.activeExpression
                    }
                )
            }
        }
    }

    private fun scheduleAutoResume() {
        autoResumeJob?.cancel()
        autoResumeJob = viewModelScope.launch {
            // Allow speaker audio hardware to release cleanly before SpeechRecognizer grabs the mic.
            delay(750L)
            val latest = _uiState.value
            if (latest.isLiveModeActive && latest.settings.liveAutoResume && !latest.isMuted) {
                startListeningCycle()
            }
        }
    }

    private fun executeSensitiveAction(action: PendingAction) {
        when (action) {
            PendingAction.ClearMemory -> {
                viewModelScope.launch {
                    memoryRepository.clearAllMemory()
                    showTransientNotice(R.string.settings_memory_cleared)
                }
                speakSystemLine("Done! Your memory is completely cleared.", _uiState.value.activeLanguageCode, MayaEmotion.NEUTRAL)
            }
            is PendingAction.OpenYouTube -> {
                launchYouTube(action.query)
                _uiState.update { it.copy(voiceState = VoiceState.IDLE, isLiveModeActive = false) }
            }
            is PendingAction.WebSearch -> {
                launchWebSearch(action.query)
                _uiState.update { it.copy(voiceState = VoiceState.IDLE, isLiveModeActive = false) }
            }
        }
    }

    private fun speakSystemLine(text: String, languageCode: String, emotion: MayaEmotion) {
        voiceOutput.speak(
            text = text,
            languageCode = languageCode,
            emotion = emotion,
            settings = _uiState.value.settings,
            elevenLabsApiKey = settingsRepository.getElevenLabsApiKey()
        )
    }

    private fun launchYouTube(query: String) {
        try {
            val intent = if (query.isBlank()) {
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com"))
            } else {
                val encoded = URLEncoder.encode(query, "UTF-8")
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$encoded"))
            }.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to open YouTube", e)
        }
    }

    private fun launchWebSearch(query: String) {
        try {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val intent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.google.com/search?q=$encoded")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to launch web search", e)
        }
    }

    private fun buildGreeting(languageMode: LanguageMode): String = when (languageMode) {
        LanguageMode.URDU -> "ہیلو! میں مایا ہوں۔ بتائیے، آج آپ کیسا محسوس کر رہے ہیں؟"
        LanguageMode.HINDI -> "नमस्ते! मैं माया हूँ। बताइए, आज आपका दिन कैसा है?"
        LanguageMode.JAPANESE -> "こんにちは、マヤです。今日はどんな一日ですか？"
        LanguageMode.ENGLISH, LanguageMode.AUTO -> "Hi! I'm Maya. I'm listening—how are you feeling today?"
    }

    private fun buildErrorSpeech(languageCode: String, kind: AiErrorKind): String = when (kind) {
        AiErrorKind.APP_CHECK_403 -> when (languageCode.lowercase()) {
            "ur" -> "سیکیورٹی ویریفکیشن بلاک ہے۔ فائر بیس ایپ چیک ٹوکن رجسٹر کریں۔"
            "hi" -> "सिक्योरिटी वेरिफिकेशन ब्लॉक है। फ़ायरबेस ऐप चेक टोकन रजिस्टर करें।"
            "ja" -> "セキュリティ認証がブロックされています。App Checkの設定を確認してください。"
            else -> "Security verification was blocked by Firebase App Check on this build."
        }
        AiErrorKind.QUOTA_429 -> when (languageCode.lowercase()) {
            "ur" -> "ابھی بہت درخواستیں آ رہی ہیں، ایک لمحے بعد دوبارہ بولیں۔"
            "hi" -> "अभी बहुत रिक्वेस्ट आ रही हैं, थोड़ा रुककर फिर बोलिए।"
            else -> "I'm a little busy right now. Please try again in a moment!"
        }
        AiErrorKind.TIMEOUT -> when (languageCode.lowercase()) {
            "ur" -> "جواب آنے میں تھوڑا وقت لگ گیا۔ پلیز دوبارہ بولیں!"
            "hi" -> "जवाब आने में थोड़ा समय लग गया। प्लीज़ दोबारा बोलिए!"
            "ja" -> "少し時間がかかりすぎました。もう一度お願いします。"
            else -> "That took a bit too long. Please say that again!"
        }
        AiErrorKind.NETWORK -> when (languageCode.lowercase()) {
            "ur" -> "انٹرنیٹ کنکشن نہیں مل رہا۔ پلیز اپنا نیٹ چیک کریں۔"
            "hi" -> "इंटरनेट कनेक्शन नहीं मिल रहा। प्लीज़ अपना नेट चेक करें।"
            else -> "I can't reach the internet right now. Please check your connection!"
        }
        AiErrorKind.MODEL_ERROR,
        AiErrorKind.GENERIC -> when (languageCode.lowercase()) {
            "ur" -> "معاف کیجیے، کنکشن میں تھوڑا مسئلہ آ گیا۔ پلیز پھر سے بولیں!"
            "hi" -> "माफ़ कीजिए, कनेक्शन में थोड़ी दिक्कत आ गई। प्लीज़ फिर से बोलिए!"
            "ja" -> "ごめんなさい、接続エラーが起きました。もう一度話しかけてください。"
            else -> "Oops, I had a quick connection hiccup. Please try again!"
        }
    }

    private fun showTransientNotice(resId: Int) {
        noticeJob?.cancel()
        noticeJob = viewModelScope.launch {
            _uiState.update { it.copy(transientNoticeRes = resId) }
            delay(2200L)
            _uiState.update { it.copy(transientNoticeRes = null) }
        }
    }

    private fun checkIsOnline(): Boolean {
        val cm = connectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun registerNetworkCallback() {
        try {
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .build()
            connectivityManager?.registerNetworkCallback(request, networkCallback)
        } catch (e: Exception) {
            Log.w(TAG, "Network callback registration skipped", e)
        }
    }

    override fun onCleared() {
        super.onCleared()
        try {
            connectivityManager?.unregisterNetworkCallback(networkCallback)
        } catch (_: Exception) {
        }
        autoResumeJob?.cancel()
        aiJob?.cancel()
        voiceInput.release()
        voiceOutput.release()
        cameraAnalyzer.release()
    }

    companion object {
        private const val TAG = "MayaViewModel"
        private const val MAX_CONSECUTIVE_EMPTY_RETRIES = 6
    }
}
