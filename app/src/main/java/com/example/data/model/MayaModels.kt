package com.example.data.model

import androidx.annotation.StringRes
import com.example.R

enum class MayaEmotion(
    val wireName: String,
    @StringRes val labelRes: Int
) {
    NEUTRAL("neutral", R.string.emotion_neutral),
    HAPPINESS("happiness", R.string.emotion_happiness),
    SADNESS("sadness", R.string.emotion_sadness),
    ANGER("anger", R.string.emotion_anger),
    EXCITEMENT("excitement", R.string.emotion_excitement),
    LONELINESS("loneliness", R.string.emotion_loneliness),
    STRESS("stress", R.string.emotion_stress),
    CONFUSION("confusion", R.string.emotion_confusion),
    FEAR("fear", R.string.emotion_fear);

    companion object {
        fun fromWire(value: String?): MayaEmotion =
            entries.firstOrNull { it.wireName.equals(value?.trim(), ignoreCase = true) } ?: NEUTRAL
    }
}

enum class MayaExpression(val wireName: String) {
    NEUTRAL("neutral"),
    HAPPY("happy"),
    SAD("sad"),
    CRYING("crying"),
    BLUSHING("blushing"),
    ANGRY("angry"),
    SURPRISED("surprised"),
    LAUGHING("laughing"),
    THINKING("thinking"),
    SPEAKING("speaking");

    companion object {
        fun fromWire(value: String?): MayaExpression =
            entries.firstOrNull { it.wireName.equals(value?.trim(), ignoreCase = true) } ?: NEUTRAL
    }
}

enum class VoiceState {
    IDLE,
    LISTENING,
    PROCESSING,
    SPEAKING,
    MUTED,
    AWAITING_CONFIRMATION,
    ERROR
}

enum class VoiceStyle(val wireName: String, @StringRes val labelRes: Int) {
    CUTE("cute", R.string.settings_style_cute),
    CALM("calm", R.string.settings_style_calm),
    ENERGETIC("energetic", R.string.settings_style_energetic);

    companion object {
        fun fromWire(value: String?): VoiceStyle =
            entries.firstOrNull { it.wireName.equals(value?.trim(), ignoreCase = true) } ?: CUTE
    }
}

enum class LanguageMode(
    val wireName: String,
    val bcp47Tag: String,
    @StringRes val labelRes: Int
) {
    AUTO("auto", "en-US", R.string.settings_lang_auto),
    ENGLISH("en", "en-US", R.string.settings_lang_en),
    URDU("ur", "ur-PK", R.string.settings_lang_ur),
    HINDI("hi", "hi-IN", R.string.settings_lang_hi),
    JAPANESE("ja", "ja-JP", R.string.settings_lang_ja);

    companion object {
        fun fromWire(value: String?): LanguageMode =
            entries.firstOrNull { it.wireName.equals(value?.trim(), ignoreCase = true) } ?: AUTO
    }
}

enum class VoiceCommand(val wireName: String) {
    NONE("none"),
    OPEN_YOUTUBE("open_youtube"),
    TELL_TIME("tell_time"),
    WEB_SEARCH("web_search"),
    REMEMBER("remember"),
    FORGET("forget"),
    CLEAR_MEMORY("clear_memory"),
    STOP_MEMORY("stop_memory"),
    START_MEMORY("start_memory"),
    STOP_LISTENING("stop_listening"),
    TURN_OFF_LIVE("turn_off_live"),
    CHANGE_VOICE_CUTE("change_voice_cute"),
    CHANGE_VOICE_CALM("change_voice_calm"),
    CHANGE_VOICE_ENERGETIC("change_voice_energetic"),
    SPEED_UP("speed_up"),
    SLOW_DOWN("slow_down"),
    TOGGLE_CAMERA("toggle_camera"),
    CONFIRM_YES("confirm_yes"),
    CONFIRM_NO("confirm_no");

    companion object {
        fun fromWire(value: String?): VoiceCommand =
            entries.firstOrNull { it.wireName.equals(value?.trim(), ignoreCase = true) } ?: NONE
    }
}

data class MayaAiResponse(
    val spokenReply: String,
    val detectedLanguage: String,
    val userEmotion: MayaEmotion,
    val mayaExpression: MayaExpression,
    val command: VoiceCommand,
    val commandArg: String,
    val needsConfirmation: Boolean
)

data class MayaSettings(
    val voiceStyle: VoiceStyle = VoiceStyle.CUTE,
    val voiceSpeed: Float = 1.0f,
    val voicePitch: Float = 1.18f,
    val languageMode: LanguageMode = LanguageMode.AUTO,
    val liveAutoResume: Boolean = true,
    val lipSyncEnabled: Boolean = true,
    val memoryEnabled: Boolean = true,
    val cameraEmotionEnabled: Boolean = false,
    val elevenLabsVoiceId: String = DEFAULT_ELEVENLABS_VOICE_ID,
    val hasElevenLabsKey: Boolean = false
) {
    companion object {
        const val DEFAULT_ELEVENLABS_VOICE_ID = "EXAVITQu4vr4xnSDxMaL"
    }
}

sealed interface PendingAction {
    data object ClearMemory : PendingAction
    data class OpenYouTube(val query: String) : PendingAction
    data class WebSearch(val query: String) : PendingAction
}

/**
 * UI state strictly excludes all recognized speech transcripts, chat messages,
 * and AI reply text to enforce Maya AI's 100% voice-only requirement.
 */
data class MayaUiState(
    val voiceState: VoiceState = VoiceState.IDLE,
    val isLiveModeActive: Boolean = false,
    val isMuted: Boolean = false,
    val isOnline: Boolean = true,
    val activeEmotion: MayaEmotion = MayaEmotion.NEUTRAL,
    val activeExpression: MayaExpression = MayaExpression.NEUTRAL,
    val activeLanguageCode: String = "en",
    val audioLevel: Float = 0f,
    val lipSyncPulse: Float = 0f,
    val memoryCount: Int = 0,
    val settings: MayaSettings = MayaSettings(),
    val pendingAction: PendingAction? = null,
    @StringRes val errorMessageRes: Int? = null,
    val showSettings: Boolean = false,
    val showMicPermissionRationale: Boolean = false,
    val showCameraPermissionNotice: Boolean = false,
    val ttsReady: Boolean = false,
    val usingElevenLabs: Boolean = false,
    @StringRes val transientNoticeRes: Int? = null
)
