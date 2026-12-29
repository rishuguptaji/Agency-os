package com.example.ui.state

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.AgencyFirestoreRepository
import com.example.data.firestore.AiSessionDoc
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "AiAdvisorViewModel"
private const val HIGH_THINKING_MODEL = "gemini-4-carbon"

sealed interface AdvisorGenState {
    data object Idle : AdvisorGenState
    data object Thinking : AdvisorGenState
    data class Streaming(val text: String) : AdvisorGenState
    data class Success(val text: String, val savedToCloud: Boolean) : AdvisorGenState
    data class Error(val message: String) : AdvisorGenState
}

sealed interface SessionsListState {
    data object Loading : SessionsListState
    data class Success(val items: List<AiSessionDoc>) : SessionsListState
    data class Error(val message: String) : SessionsListState
}

class AiAdvisorViewModel(
    private val userId: String,
    private val firestoreRepo: AgencyFirestoreRepository
) : ViewModel() {

    // Per user feature request: gemini-4-carbon with ThinkingLevel.HIGH and NO maxOutputTokens.
    private val model: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = HIGH_THINKING_MODEL,
            systemInstruction = content {
                text(
                    "You are a concise executive operations advisor for a single digital agency in India (INR, GST CGST/SGST vs IGST, April-March FY, Asia/Kolkata). Answer clearly with actionable steps."
                )
            },
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.HIGH
                }
            }
        )
    }

    private val _promptInput = MutableStateFlow("")
    val promptInput: StateFlow<String> = _promptInput.asStateFlow()

    private val _genState = MutableStateFlow<AdvisorGenState>(AdvisorGenState.Idle)
    val genState: StateFlow<AdvisorGenState> = _genState.asStateFlow()

    val sessionsState: StateFlow<SessionsListState> = firestoreRepo.observeAiSessions(userId)
        .map<List<AiSessionDoc>, SessionsListState> { SessionsListState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val root = firestoreError ?: error
            emit(SessionsListState.Error(root.message ?: "Failed to load saved sessions."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = SessionsListState.Loading
        )

    fun onPromptChanged(value: String) {
        _promptInput.value = value.take(4000)
    }

    fun submitPrompt() {
        val prompt = _promptInput.value.trim()
        if (prompt.isEmpty()) return

        viewModelScope.launch {
            _genState.value = AdvisorGenState.Thinking
            try {
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        _genState.value = AdvisorGenState.Streaming(buffer.toString())
                    }
                }
                val finalAnswer = buffer.toString().trim()
                if (finalAnswer.isEmpty()) {
                    _genState.value = AdvisorGenState.Error("Model returned an empty response.")
                    return@launch
                }

                val saveResult = firestoreRepo.saveAiSession(
                    prompt = prompt,
                    response = finalAnswer,
                    modelName = HIGH_THINKING_MODEL,
                    thinkingLevel = "HIGH"
                )
                _genState.value = AdvisorGenState.Success(
                    text = finalAnswer,
                    savedToCloud = saveResult.isSuccess
                )
                _promptInput.value = ""
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "High-thinking Gemini generation failed", e)
                _genState.value = AdvisorGenState.Error(
                    e.localizedMessage ?: "AI request failed."
                )
            }
        }
    }

    fun deleteSession(sessionId: String) {
        viewModelScope.launch {
            firestoreRepo.deleteAiSession(sessionId)
        }
    }
}
