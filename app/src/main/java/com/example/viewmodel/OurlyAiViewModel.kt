package com.example.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "OurlyAiViewModel"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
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

data class AiDateIdea(
    val title: String,
    val description: String,
    val category: String,
    val suggestedTime: String,
    val locationHint: String
)

sealed interface DateIdeasUiState {
    data object Idle : DateIdeasUiState
    data object Loading : DateIdeasUiState
    data class Success(val ideas: List<AiDateIdea>) : DateIdeasUiState
    data class Error(val message: String) : DateIdeasUiState
}

sealed interface SparkTextUiState {
    data object Idle : SparkTextUiState
    data object Loading : SparkTextUiState
    data class Streaming(val text: String) : SparkTextUiState
    data class Success(val text: String) : SparkTextUiState
    data class Error(val message: String) : SparkTextUiState
}

data class AiCompanionMessage(
    val id: String,
    val isUser: Boolean,
    val text: String
)

sealed interface CaptionUiState {
    data object Idle : CaptionUiState
    data object Loading : CaptionUiState
    data class Success(val caption: String) : CaptionUiState
    data class Error(val message: String) : CaptionUiState
}

class OurlyAiViewModel : ViewModel() {

    private val systemPrompt = content {
        text(
            "You are a warm, thoughtful relationship companion inside Ourly, a private app for two partners. " +
                "Write naturally, sincerely, and concisely—never cheesy or overly formal. " +
                "Keep answers practical, loving, and easy to act on."
        )
    }

    private fun createTextModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryTextModel by lazy {
        createTextModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackTextModel by lazy {
        createTextModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val dateIdeasSchema = Schema.obj(
        properties = mapOf(
            "ideas" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "title" to Schema.string(description = "Short, inviting date or activity title"),
                        "description" to Schema.string(description = "Warm 1-2 sentence plan describing what to do together"),
                        "category" to Schema.enumeration(
                            values = listOf("Date", "Trip", "Reminder", "Milestone"),
                            description = "Best matching category"
                        ),
                        "suggestedTime" to Schema.string(description = "Suggested time label such as 7:30 PM or Sunday Morning"),
                        "locationHint" to Schema.string(description = "Short setting hint such as Cozy Living Room, Local Cafe, or Video Call")
                    )
                ),
                description = "Exactly 3 tailored date or activity ideas for the couple"
            )
        )
    )

    private fun createDateIdeasModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            systemInstruction = systemPrompt,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = dateIdeasSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            }
        )

    private val primaryDateIdeasModel by lazy {
        createDateIdeasModel(PRIMARY_MODEL, ThinkingLevel.LOW)
    }

    private val fallbackDateIdeasModel by lazy {
        createDateIdeasModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL)
    }

    private val _dateIdeasState = MutableStateFlow<DateIdeasUiState>(DateIdeasUiState.Idle)
    val dateIdeasState: StateFlow<DateIdeasUiState> = _dateIdeasState.asStateFlow()

    private val _sparkState = MutableStateFlow<SparkTextUiState>(SparkTextUiState.Idle)
    val sparkState: StateFlow<SparkTextUiState> = _sparkState.asStateFlow()

    private val _chatMessages = MutableStateFlow<List<AiCompanionMessage>>(emptyList())
    val chatMessages: StateFlow<List<AiCompanionMessage>> = _chatMessages.asStateFlow()

    private val _chatStreamingText = MutableStateFlow<String?>(null)
    val chatStreamingText: StateFlow<String?> = _chatStreamingText.asStateFlow()

    private val _chatLoading = MutableStateFlow(false)
    val chatLoading: StateFlow<Boolean> = _chatLoading.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val _captionState = MutableStateFlow<CaptionUiState>(CaptionUiState.Idle)
    val captionState: StateFlow<CaptionUiState> = _captionState.asStateFlow()

    private val conversationHistory = mutableListOf<Content>()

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
        primary: GenerativeModel = primaryTextModel,
        fallback: GenerativeModel = fallbackTextModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    // 1. Structured JSON Date & Activity Ideas (Streaming + Schema.obj)
    fun generateDateIdeas(
        vibe: String,
        myName: String,
        partnerName: String,
        daysTogether: Long,
        distanceKm: Double?,
        myMood: String,
        partnerMood: String
    ) {
        viewModelScope.launch {
            _dateIdeasState.value = DateIdeasUiState.Loading
            val distanceContext = when {
                distanceKm == null -> "Distance unknown."
                distanceKm > 50.0 -> "They are currently %.0f km apart (long-distance friendly options welcome).".format(distanceKm)
                else -> "They are nearby (about %.1f km apart).".format(distanceKm)
            }
            val prompt = buildString {
                append("Suggest 3 creative, heartfelt date or activity ideas for $myName and $partnerName. ")
                append("Requested vibe: $vibe. ")
                if (daysTogether > 0) append("They have been together for $daysTogether days. ")
                append("$distanceContext ")
                if (myMood.isNotBlank()) append("$myName feels $myMood. ")
                if (partnerMood.isNotBlank()) append("$partnerName feels $partnerMood. ")
                append("Make each idea distinct, specific, and immediately doable.")
            }

            try {
                val jsonString = runWithFallback(
                    primary = primaryDateIdeasModel,
                    fallback = fallbackDateIdeasModel
                ) { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        buffer.append(chunk.text.orEmpty())
                    }
                    buffer.toString()
                }
                if (jsonString.isBlank()) {
                    _dateIdeasState.value = DateIdeasUiState.Error("Gemini returned an empty response. Please try again.")
                    return@launch
                }

                val root = JSONObject(jsonString)
                val array = root.getJSONArray("ideas")
                val parsed = buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        add(
                            AiDateIdea(
                                title = obj.getString("title"),
                                description = obj.getString("description"),
                                category = obj.optString("category", "Date"),
                                suggestedTime = obj.optString("suggestedTime", "Evening"),
                                locationHint = obj.optString("locationHint", "Together")
                            )
                        )
                    }
                }
                if (parsed.isEmpty()) {
                    _dateIdeasState.value = DateIdeasUiState.Error("No date ideas were returned. Please try again.")
                } else {
                    _dateIdeasState.value = DateIdeasUiState.Success(parsed)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Date idea generation timed out", e)
                _dateIdeasState.value = DateIdeasUiState.Error("Request timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to generate date ideas", e)
                _dateIdeasState.value = DateIdeasUiState.Error(
                    e.localizedMessage ?: "Failed to generate date ideas."
                )
            }
        }
    }

    // 2. Streaming Daily Conversation Spark / Love Note Writer
    fun generateSpark(
        sparkType: String,
        myName: String,
        partnerName: String,
        daysTogether: Long,
        partnerMood: String
    ) {
        viewModelScope.launch {
            _sparkState.value = SparkTextUiState.Loading
            val prompt = when (sparkType) {
                "Love Note" -> "Write a short, sincere 2-3 sentence love note from $myName to $partnerName" +
                    (if (daysTogether > 0) " after $daysTogether days together" else "") +
                    (if (partnerMood.isNotBlank()) ", keeping in mind $partnerName is feeling $partnerMood" else "") +
                    ". Output only the note text ready to send."
                "Cheer Up" -> "Write a warm, comforting 2-3 sentence message from $myName to brighten $partnerName's day" +
                    (if (partnerMood.isNotBlank()) " (currently feeling $partnerMood)" else "") +
                    ". Output only the message text ready to send."
                "Milestone Toast" -> "Write a heartfelt 2-3 sentence celebration note for $myName and $partnerName" +
                    (if (daysTogether > 0) " celebrating $daysTogether days together" else "") +
                    ". Output only the note text ready to share."
                else -> "Give one meaningful, warm conversation question $myName can ask $partnerName tonight to feel closer, " +
                    "plus a short 1-sentence follow-up prompt. Keep it concise and ready to paste into chat."
            }

            try {
                val fullText = runWithFallback { model ->
                    _sparkState.value = SparkTextUiState.Loading
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            _sparkState.value = SparkTextUiState.Streaming(buffer.toString())
                        }
                    }
                    buffer.toString()
                }
                if (fullText.isNotBlank()) {
                    _sparkState.value = SparkTextUiState.Success(fullText.trim())
                } else {
                    _sparkState.value = SparkTextUiState.Error("Gemini returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Spark generation timed out", e)
                _sparkState.value = SparkTextUiState.Error("Generation timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Spark generation failed", e)
                _sparkState.value = SparkTextUiState.Error(
                    e.localizedMessage ?: "Failed to generate spark."
                )
            }
        }
    }

    // 3. Multi-turn Streaming Couple Companion Chat
    fun sendCompanionPrompt(userText: String, coupleContext: String) {
        val trimmed = userText.trim()
        if (trimmed.isBlank() || _chatLoading.value) return

        viewModelScope.launch {
            _chatError.value = null
            _chatLoading.value = true
            _chatStreamingText.value = null

            val userMsg = AiCompanionMessage(
                id = "u_${System.currentTimeMillis()}",
                isUser = true,
                text = trimmed
            )
            _chatMessages.value = _chatMessages.value + userMsg

            val contextualPrompt = if (conversationHistory.isEmpty() && coupleContext.isNotBlank()) {
                "Context about this couple: $coupleContext\n\nQuestion: $trimmed"
            } else {
                trimmed
            }

            try {
                val replyText = runWithFallback { model ->
                    val chat = model.startChat(history = conversationHistory.toList())
                    val buffer = StringBuilder()
                    chat.sendMessageStream(contextualPrompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            buffer.append(delta)
                            _chatStreamingText.value = buffer.toString()
                        }
                    }
                    buffer.toString()
                }

                _chatStreamingText.value = null
                _chatLoading.value = false

                if (replyText.isNotBlank()) {
                    val cleaned = replyText.trim()
                    conversationHistory.add(content("user") { text(contextualPrompt) })
                    conversationHistory.add(content("model") { text(cleaned) })
                    _chatMessages.value = _chatMessages.value + AiCompanionMessage(
                        id = "m_${System.currentTimeMillis()}",
                        isUser = false,
                        text = cleaned
                    )
                } else {
                    _chatError.value = "Gemini returned an empty reply. Please try again."
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Companion chat timed out", e)
                _chatStreamingText.value = null
                _chatLoading.value = false
                _chatError.value = "Response timed out. Please try again."
            } catch (e: CancellationException) {
                _chatStreamingText.value = null
                _chatLoading.value = false
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Companion chat failed", e)
                _chatStreamingText.value = null
                _chatLoading.value = false
                _chatError.value = e.localizedMessage ?: "Could not reach Gemini right now."
            }
        }
    }

    fun clearCompanionChat() {
        conversationHistory.clear()
        _chatMessages.value = emptyList()
        _chatStreamingText.value = null
        _chatError.value = null
    }

    // 4. Multimodal Vision Captioning for Quick Snap Photos
    fun suggestPhotoCaption(bitmap: Bitmap, locationHint: String) {
        viewModelScope.launch {
            _captionState.value = CaptionUiState.Loading
            val prompt = content {
                image(bitmap)
                text(
                    "Write one warm, natural, short caption (max 12 words) for this photo being shared between two partners" +
                        (if (locationHint.isNotBlank()) " near $locationHint" else "") +
                        ". Return only the caption text with no quotes or hashtags."
                )
            }
            try {
                val captionText = runWithFallback { model ->
                    val buffer = StringBuilder()
                    model.generateContentStream(prompt).collect { chunk ->
                        buffer.append(chunk.text.orEmpty())
                    }
                    buffer.toString().trim().trim('"')
                }
                if (captionText.isNotBlank()) {
                    _captionState.value = CaptionUiState.Success(captionText)
                } else {
                    _captionState.value = CaptionUiState.Error("Could not generate a caption.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Photo caption timed out", e)
                _captionState.value = CaptionUiState.Error("Caption request timed out.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Photo caption failed", e)
                _captionState.value = CaptionUiState.Error(
                    e.localizedMessage ?: "Caption suggestion failed."
                )
            }
        }
    }

    fun resetCaptionState() {
        _captionState.value = CaptionUiState.Idle
    }
}
