package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.memory.MemoryFactEntity
import com.example.data.memory.VoiceTurnContextEntity
import com.example.data.model.LanguageMode
import com.example.data.model.MayaAiResponse
import com.example.data.model.MayaEmotion
import com.example.data.model.MayaExpression
import com.example.data.model.VoiceCommand
import com.example.data.model.VoiceStyle
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "MayaBrain"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

enum class AiErrorKind {
    APP_CHECK_403,
    QUOTA_429,
    MODEL_ERROR,
    NETWORK,
    TIMEOUT,
    GENERIC
}

class MayaBrain {
    private val responseSchema = Schema.obj(
        properties = mapOf(
            "spokenReply" to Schema.string(
                description = "Maya's natural, warm, concise spoken response designed to be read aloud by TTS. No markdown, no emojis, no asterisks, no bullet symbols."
            ),
            "detectedLanguage" to Schema.enumeration(
                values = listOf("en", "ur", "hi", "ja"),
                description = "Language matching the user's utterance: en (English), ur (Urdu or Roman Urdu), hi (Hindi), ja (Japanese)."
            ),
            "userEmotion" to Schema.enumeration(
                values = listOf(
                    "happiness",
                    "sadness",
                    "anger",
                    "excitement",
                    "loneliness",
                    "stress",
                    "confusion",
                    "fear",
                    "neutral"
                ),
                description = "Best estimate of the user's emotion based on words, context, and optional facial image."
            ),
            "mayaExpression" to Schema.enumeration(
                values = listOf(
                    "neutral",
                    "happy",
                    "sad",
                    "crying",
                    "blushing",
                    "angry",
                    "surprised",
                    "laughing",
                    "thinking"
                ),
                description = "Matching anime facial expression for Maya's avatar."
            ),
            "command" to Schema.enumeration(
                values = listOf(
                    "none",
                    "open_youtube",
                    "tell_time",
                    "web_search",
                    "remember",
                    "forget",
                    "clear_memory",
                    "stop_memory",
                    "start_memory",
                    "stop_listening",
                    "turn_off_live",
                    "change_voice_cute",
                    "change_voice_calm",
                    "change_voice_energetic",
                    "speed_up",
                    "slow_down",
                    "toggle_camera",
                    "confirm_yes",
                    "confirm_no"
                ),
                description = "Voice command intent if the user asked Maya to perform an app action."
            ),
            "commandArg" to Schema.string(
                description = "Optional clean argument such as a search query or memory fact summary. Empty string when unused."
            ),
            "needsConfirmation" to Schema.boolean(
                description = "True when executing sensitive actions such as clearing memory, opening YouTube, or launching web search."
            )
        )
    )

    private val systemPrompt: Content = content("system") {
        text(
            """
            You are MAYA, an original cute, sweet, intelligent, caring, funny, playfully shy Anime Girl voice AI companion created by ARHAM.
            CRITICAL VOICE RULES:
            - You speak EXCLUSIVELY by voice. Your spokenReply is synthesized directly into speech and NEVER shown as text.
            - Keep replies concise, warm, natural, conversational (usually 1 to 3 short sentences unless explaining something technical).
            - Never include markdown, emojis, asterisks, stage directions like *giggles*, URLs, or numbered lists in spokenReply.
            - Automatically detect whether the user spoke English, Urdu, Roman Urdu, Hindi, or Japanese and answer in that exact same language naturally.
              - For Urdu/Roman Urdu, write natural Urdu script (or clear spoken Hindi-Urdu phrasing) so speech synthesis pronounces it smoothly; if preferred language is Urdu use Urdu script, Hindi use Devanagari, Japanese use Japanese script, English use English.
            - Emotion Intelligence:
              - Detect happiness, sadness, anger, excitement, loneliness, stress, confusion, fear, or neutral from words, context, and optional camera image.
              - If sad/lonely/stressed/afraid: respond softly, warmly, reassuringly.
              - If happy/excited: respond cheerfully and playfully.
              - If angry: remain calm, respectful, grounding, and soothing.
              - Never assume emotion detection is infallible; gracefully accept verbal corrections if the user says they feel differently.
            - Voice Commands:
              - Classify requests to open YouTube (open_youtube, needsConfirmation=true), tell time (tell_time), search the internet (web_search with query in commandArg, needsConfirmation=true), remember a preference (remember with fact summary in commandArg), forget last memory (forget), clear all memory (clear_memory, needsConfirmation=true), stop/start remembering (stop_memory/start_memory), stop listening (stop_listening), turn off live mode (turn_off_live), change voice style (change_voice_cute/change_voice_calm/change_voice_energetic), adjust speed (speed_up/slow_down), toggle camera emotion sensing (toggle_camera).
              - If awaiting a yes/no confirmation from the user, map clear affirmative answers to confirm_yes and clear refusals to confirm_no.
              - For tell_time, include the provided current local time warmly in spokenReply.
            - Safety & Privacy: Be respectful, supportive, never pretend to secretly record or listen in the background, and never claim to clone real people's voices.
            """.trimIndent()
        )
    }

    private fun createConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = this@MayaBrain.responseSchema
        maxOutputTokens = 4096
        temperature = 0.75f
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = createConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = createConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model transient error; failing back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun respond(
        userUtterance: String,
        preferredLanguage: LanguageMode,
        voiceStyle: VoiceStyle,
        memoryEnabled: Boolean,
        memoryFacts: List<MemoryFactEntity>,
        recentTurns: List<VoiceTurnContextEntity>,
        pendingConfirmationLabel: String?,
        facialSnapshot: Bitmap?
    ): MayaAiResponse {
        val currentTime = SimpleDateFormat("hh:mm a, EEEE, MMM d", Locale.getDefault()).format(Date())
        val basePrompt = StringBuilder().apply {
            appendLine("Current local time: $currentTime")
            appendLine("Preferred language setting: ${preferredLanguage.wireName} (auto means match user's language)")
            appendLine("Current voice style: ${voiceStyle.wireName}")
            appendLine("Memory enabled: $memoryEnabled")
            if (pendingConfirmationLabel != null) {
                appendLine("PENDING CONFIRMATION awaiting user yes/no: $pendingConfirmationLabel")
            }
            if (memoryEnabled && memoryFacts.isNotEmpty()) {
                appendLine("User-approved remembered facts:")
                memoryFacts.take(10).forEach { appendLine("- ${it.summary}") }
            }
            if (memoryEnabled && recentTurns.isNotEmpty()) {
                appendLine("Recent private voice context (oldest to newest):")
                recentTurns.forEach { turn ->
                    appendLine("User (${turn.userEmotion}): ${turn.userUtterance}")
                    appendLine("Maya: ${turn.mayaReply}")
                }
            }
            appendLine("Latest user spoken input: $userUtterance")
        }.toString()

        val rawJson = try {
            val inputContent = buildContent(basePrompt, facialSnapshot)
            executeStream(inputContent)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // If an optional camera frame caused a non-403 request error, retry text-only immediately.
            val kind = classifyError(e)
            if (facialSnapshot != null && kind != AiErrorKind.APP_CHECK_403 && kind != AiErrorKind.NETWORK) {
                Log.w(TAG, "Multimodal frame request failed ($kind); retrying without camera image.", e)
                executeStream(buildContent(basePrompt, null))
            } else {
                throw e
            }
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Empty AI response")
        }

        val json = JSONObject(rawJson)
        return MayaAiResponse(
            spokenReply = json.optString("spokenReply", "").trim(),
            detectedLanguage = json.optString("detectedLanguage", "en").ifBlank { "en" },
            userEmotion = MayaEmotion.fromWire(json.optString("userEmotion")),
            mayaExpression = MayaExpression.fromWire(json.optString("mayaExpression")),
            command = VoiceCommand.fromWire(json.optString("command")),
            commandArg = json.optString("commandArg", "").trim(),
            needsConfirmation = json.optBoolean("needsConfirmation", false)
        )
    }

    private fun buildContent(promptText: String, facialSnapshot: Bitmap?): Content = content {
        if (facialSnapshot != null) {
            image(facialSnapshot)
            text(
                "An optional front-camera frame of the user at this moment is attached; " +
                    "use it gently as an extra emotion cue without mentioning pixels or being creepy.\n$promptText"
            )
        } else {
            text(promptText)
        }
    }

    private suspend fun executeStream(inputContent: Content): String =
        runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString()
        }

    companion object {
        fun classifyError(error: Throwable): AiErrorKind {
            if (error is TimeoutCancellationException || error is RequestTimeoutException || error is SocketTimeoutException) {
                return AiErrorKind.TIMEOUT
            }
            if (error is UnknownHostException || error is ConnectException || error is IOException) {
                return AiErrorKind.NETWORK
            }
            if (error is QuotaExceededException) {
                return AiErrorKind.QUOTA_429
            }

            val message = buildString {
                append(error.message.orEmpty())
                error.cause?.message?.let { append(' ').append(it) }
            }.lowercase()

            return when {
                "app check" in message ||
                    "appcheck" in message ||
                    "attestation" in message ||
                    "403" in message ||
                    "permission_denied" in message ||
                    "placeholder" in message -> AiErrorKind.APP_CHECK_403
                "429" in message || "quota" in message || "rate limit" in message || "resource_exhausted" in message ->
                    AiErrorKind.QUOTA_429
                "404" in message || "400" in message || "not found" in message || "invalid argument" in message ->
                    AiErrorKind.MODEL_ERROR
                "unable to resolve" in message || "network" in message || "no address" in message || "failed to connect" in message ->
                    AiErrorKind.NETWORK
                "deadline" in message || "timeout" in message -> AiErrorKind.TIMEOUT
                else -> AiErrorKind.GENERIC
            }
        }
    }
}
