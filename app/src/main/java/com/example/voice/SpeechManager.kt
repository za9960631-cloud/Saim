package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class SpeechEvent(
    val isListening: Boolean = false,
    val partialText: String = "",
    val finalText: String? = null,
    val rmsNormalized: Float = 0f,
    val errorMessage: String? = null,
    val eventId: Long = 0L
)

class SpeechManager(private val context: Context) {

    private var recognizer: SpeechRecognizer? = null
    private var counter = 0L

    private val _state = MutableStateFlow(SpeechEvent())
    val state: StateFlow<SpeechEvent> = _state.asStateFlow()

    val isAvailable: Boolean
        get() = SpeechRecognizer.isRecognitionAvailable(context)

    fun startListening() {
        if (!isAvailable) {
            emitError("Speech recognition isn't available on this device. You can type instead.")
            return
        }

        destroy()
        val instance = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = instance

        instance.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                _state.value = SpeechEvent(isListening = true, eventId = nextId())
            }

            override fun onBeginningOfSpeech() {
                _state.value = _state.value.copy(isListening = true, errorMessage = null)
            }

            override fun onRmsChanged(rmsdB: Float) {
                val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                _state.value = _state.value.copy(rmsNormalized = normalized)
            }

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() {
                _state.value = _state.value.copy(isListening = false, rmsNormalized = 0f)
            }

            override fun onError(error: Int) {
                val message = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "I hit an audio issue. Mind trying again?"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Mic permission is needed to hear you."
                    SpeechRecognizer.ERROR_NETWORK,
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network dropped while listening. Try typing or retry."
                    SpeechRecognizer.ERROR_NO_MATCH -> "I didn't catch that. Tap the mic and try once more."
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "I didn't hear anything just then."
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "The mic is busy right now. Give it a second."
                    else -> "Couldn't hear you clearly. Try again or type it out."
                }
                _state.value = SpeechEvent(
                    isListening = false,
                    errorMessage = message,
                    eventId = nextId()
                )
            }

            override fun onResults(results: Bundle?) {
                val best = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                if (!best.isNullOrEmpty()) {
                    _state.value = SpeechEvent(
                        isListening = false,
                        finalText = best,
                        eventId = nextId()
                    )
                } else {
                    _state.value = SpeechEvent(
                        isListening = false,
                        errorMessage = "I didn't catch that. Try speaking again.",
                        eventId = nextId()
                    )
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                if (partial.isNotBlank()) {
                    _state.value = _state.value.copy(partialText = partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try {
            instance.startListening(intent)
        } catch (_: SecurityException) {
            emitError("Mic permission was denied.")
        } catch (err: Exception) {
            emitError(err.localizedMessage ?: "Couldn't start listening.")
        }
    }

    fun stopListening() {
        try {
            recognizer?.stopListening()
        } catch (_: Exception) {
            // Safe ignore
        }
        _state.value = _state.value.copy(isListening = false, rmsNormalized = 0f)
    }

    fun clearFinalResult() {
        _state.value = _state.value.copy(finalText = null, partialText = "", errorMessage = null)
    }

    fun destroy() {
        try {
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {
            // Safe ignore
        }
        recognizer = null
    }

    private fun emitError(message: String) {
        _state.value = SpeechEvent(isListening = false, errorMessage = message, eventId = nextId())
    }

    private fun nextId(): Long = ++counter
}
