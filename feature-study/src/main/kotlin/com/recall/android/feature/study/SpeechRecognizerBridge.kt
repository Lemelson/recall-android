package com.recall.android.feature.study

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/**
 * Lightweight, lifecycle-safe handle for launching Android [SpeechRecognizer]
 * from Compose with automatic `RECORD_AUDIO` runtime permission handling.
 */
class SpeechRecognitionLauncher internal constructor(
    val isAvailable: Boolean,
    private val onStart: (languageCode: String, expectedCandidates: List<String>) -> Unit,
    private val onStop: () -> Unit,
) {
    fun startListening(languageCode: String, expectedCandidates: List<String>) {
        onStart(languageCode, expectedCandidates)
    }

    fun stopListening() {
        onStop()
    }
}

@Composable
fun rememberSpeechRecognitionLauncher(
    onListeningStarted: () -> Unit,
    onPartialResult: (String) -> Unit,
    onResult: (transcript: String, expectedCandidates: List<String>) -> Unit,
    onError: (String) -> Unit,
): SpeechRecognitionLauncher {
    val context = LocalContext.current
    val currentOnStart by rememberUpdatedState(onListeningStarted)
    val currentOnPartial by rememberUpdatedState(onPartialResult)
    val currentOnResult by rememberUpdatedState(onResult)
    val currentOnError by rememberUpdatedState(onError)

    val isAvailable = remember(context) {
        runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
    }

    var recognizer by remember { mutableStateOf<SpeechRecognizer?>(null) }
    var pendingRequest by remember { mutableStateOf<Pair<String, List<String>>?>(null) }
    var activeExpected by remember { mutableStateOf<List<String>>(emptyList()) }

    fun destroyRecognizer() {
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    fun beginRecognition(languageCode: String, expectedCandidates: List<String>) {
        if (!isAvailable) {
            currentOnError("Speech recognition is unavailable on this device.")
            return
        }
        destroyRecognizer()
        activeExpected = expectedCandidates

        val sr = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        if (sr == null) {
            currentOnError("Could not initialize speech recognizer.")
            return
        }
        recognizer = sr

        sr.setRecognitionListener(
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    currentOnStart()
                }

                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit

                override fun onError(error: Int) {
                    val message = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            "Microphone permission is required to check pronunciation."
                        SpeechRecognizer.ERROR_NETWORK,
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            "Network issue during speech recognition. Check connection or offline voice pack."
                        SpeechRecognizer.ERROR_NO_MATCH ->
                            "Didn't catch that. Speak clearly and try again."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                            "No speech detected. Tap Speak to try again."
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                            "Speech recognizer is busy. Try again in a moment."
                        else -> "Speech recognition failed (code $error)."
                    }
                    currentOnError(message)
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val best = matches?.firstOrNull().orEmpty()
                    currentOnResult(best, activeExpected)
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        currentOnPartial(partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            },
        )

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            if (languageCode.isNotBlank()) {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageCode)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageCode)
            }
        }

        currentOnStart()
        runCatching {
            sr.startListening(intent)
        }.onFailure { err ->
            currentOnError("Could not start microphone: ${err.message ?: "unknown error"}")
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val req = pendingRequest
        pendingRequest = null
        if (granted && req != null) {
            beginRecognition(req.first, req.second)
        } else if (!granted) {
            currentOnError("Microphone permission denied. Allow microphone access to check pronunciation.")
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            destroyRecognizer()
        }
    }

    return remember(isAvailable) {
        SpeechRecognitionLauncher(
            isAvailable = isAvailable,
            onStart = { languageCode, expectedCandidates ->
                val hasPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                if (hasPermission) {
                    beginRecognition(languageCode, expectedCandidates)
                } else {
                    pendingRequest = languageCode to expectedCandidates
                    permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            },
            onStop = {
                runCatching { recognizer?.stopListening() }
            },
        )
    }
}
