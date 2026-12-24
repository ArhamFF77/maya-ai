package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.data.model.LanguageMode
import com.example.data.model.MayaSettings
import com.example.data.model.VoiceStyle
import com.example.data.security.SecureKeyStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

private val Context.mayaSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "maya_ai_settings"
)

class SettingsRepository(private val context: Context) {
    private val secureKeyStore = SecureKeyStore(context)
    private val keyPresentFlow = MutableStateFlow(hasEffectiveElevenLabsKey())

    val settingsFlow: Flow<MayaSettings> = combine(
        context.mayaSettingsDataStore.data,
        keyPresentFlow
    ) { prefs, hasKey ->
        MayaSettings(
            voiceStyle = VoiceStyle.fromWire(prefs[KEY_VOICE_STYLE]),
            voiceSpeed = (prefs[KEY_VOICE_SPEED] ?: 1.0f).coerceIn(0.70f, 1.35f),
            voicePitch = (prefs[KEY_VOICE_PITCH] ?: 1.18f).coerceIn(0.85f, 1.45f),
            languageMode = LanguageMode.fromWire(prefs[KEY_LANGUAGE_MODE]),
            liveAutoResume = prefs[KEY_LIVE_AUTO_RESUME] ?: true,
            lipSyncEnabled = prefs[KEY_LIP_SYNC] ?: true,
            memoryEnabled = prefs[KEY_MEMORY_ENABLED] ?: true,
            cameraEmotionEnabled = prefs[KEY_CAMERA_EMOTION] ?: false,
            elevenLabsVoiceId = prefs[KEY_ELEVEN_VOICE_ID]?.takeIf { it.isNotBlank() }
                ?: MayaSettings.DEFAULT_ELEVENLABS_VOICE_ID,
            hasElevenLabsKey = hasKey
        )
    }

    suspend fun setVoiceStyle(style: VoiceStyle) {
        context.mayaSettingsDataStore.edit { it[KEY_VOICE_STYLE] = style.wireName }
    }

    suspend fun setVoiceSpeed(speed: Float) {
        context.mayaSettingsDataStore.edit { it[KEY_VOICE_SPEED] = speed.coerceIn(0.70f, 1.35f) }
    }

    suspend fun setVoicePitch(pitch: Float) {
        context.mayaSettingsDataStore.edit { it[KEY_VOICE_PITCH] = pitch.coerceIn(0.85f, 1.45f) }
    }

    suspend fun setLanguageMode(mode: LanguageMode) {
        context.mayaSettingsDataStore.edit { it[KEY_LANGUAGE_MODE] = mode.wireName }
    }

    suspend fun setLiveAutoResume(enabled: Boolean) {
        context.mayaSettingsDataStore.edit { it[KEY_LIVE_AUTO_RESUME] = enabled }
    }

    suspend fun setLipSyncEnabled(enabled: Boolean) {
        context.mayaSettingsDataStore.edit { it[KEY_LIP_SYNC] = enabled }
    }

    suspend fun setMemoryEnabled(enabled: Boolean) {
        context.mayaSettingsDataStore.edit { it[KEY_MEMORY_ENABLED] = enabled }
    }

    suspend fun setCameraEmotionEnabled(enabled: Boolean) {
        context.mayaSettingsDataStore.edit { it[KEY_CAMERA_EMOTION] = enabled }
    }

    suspend fun setElevenLabsVoiceId(voiceId: String) {
        val cleaned = voiceId.trim()
        context.mayaSettingsDataStore.edit {
            it[KEY_ELEVEN_VOICE_ID] = cleaned.ifEmpty { MayaSettings.DEFAULT_ELEVENLABS_VOICE_ID }
        }
    }

    fun saveElevenLabsApiKey(apiKey: String) {
        secureKeyStore.saveApiKey(apiKey)
        keyPresentFlow.value = hasEffectiveElevenLabsKey()
    }

    fun getElevenLabsApiKey(): String? =
        secureKeyStore.getApiKey() ?: getBuildConfigElevenLabsKey()

    fun clearElevenLabsApiKey() {
        secureKeyStore.clearApiKey()
        keyPresentFlow.value = hasEffectiveElevenLabsKey()
    }

    private fun hasEffectiveElevenLabsKey(): Boolean =
        secureKeyStore.hasApiKey() || getBuildConfigElevenLabsKey() != null

    private fun getBuildConfigElevenLabsKey(): String? {
        val raw = BuildConfig.ELEVENLABS_API_KEY.trim()
        return raw.takeIf { it.isNotEmpty() && it != PLACEHOLDER_ELEVENLABS_KEY }
    }

    companion object {
        private const val PLACEHOLDER_ELEVENLABS_KEY = "MY_ELEVENLABS_API_KEY"
        private val KEY_VOICE_STYLE = stringPreferencesKey("voice_style")
        private val KEY_VOICE_SPEED = floatPreferencesKey("voice_speed")
        private val KEY_VOICE_PITCH = floatPreferencesKey("voice_pitch")
        private val KEY_LANGUAGE_MODE = stringPreferencesKey("language_mode")
        private val KEY_LIVE_AUTO_RESUME = booleanPreferencesKey("live_auto_resume")
        private val KEY_LIP_SYNC = booleanPreferencesKey("lip_sync_enabled")
        private val KEY_MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        private val KEY_CAMERA_EMOTION = booleanPreferencesKey("camera_emotion_enabled")
        private val KEY_ELEVEN_VOICE_ID = stringPreferencesKey("eleven_labs_voice_id")
    }
}
